package ma.vigiesoc.auth;

import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Session partielle : entre le mot de passe et la MFA. Elle ne donne aucun droit, car Spring Security ne la connaît
 * pas ; seules les étapes de connexion la lisent.
 */
@Component
class SessionConnexion {

    private static final String ATTRIBUT_PARTIELLE = "vigiesoc.sessionPartielle";
    private static final Duration DUREE = Duration.ofMinutes(5);

    private final Clock horloge;
    private final CsrfTokenRepository jetonsCsrf;

    SessionConnexion(Clock horloge, CsrfTokenRepository jetonsCsrf) {
        this.horloge = horloge;
        this.jetonsCsrf = jetonsCsrf;
    }

    record Partielle(UUID utilisateurId, EtapeConnexion etape, Instant expireLe) implements Serializable {
    }

    void ouvrirPartielle(HttpServletRequest requete, UUID utilisateurId, EtapeConnexion etape) {
        fermer(requete);
        HttpSession session = requete.getSession(true);
        session.setMaxInactiveInterval((int) DUREE.toSeconds());
        session.setAttribute(ATTRIBUT_PARTIELLE, new Partielle(utilisateurId, etape, horloge.instant().plus(DUREE)));
    }

    /** Connexion terminée : nouvel identifiant de session et nouveau jeton CSRF (contre la fixation de session). */
    void ouvrirComplete(HttpServletRequest requete, HttpServletResponse reponse, UUID utilisateurId) {
        fermer(requete);
        HttpSession session = requete.getSession(true);
        session.setAttribute(ContexteSecuriteRepository.ATTRIBUT_UTILISATEUR, utilisateurId);
        session.setAttribute(ContexteSecuriteRepository.ATTRIBUT_CONNECTE_LE, horloge.instant());
        jetonsCsrf.saveToken(jetonsCsrf.generateToken(requete), requete, reponse);
    }

    /** L'utilisateur qui a réussi le mot de passe et qui est bien à cette étape ; sinon 401. */
    UUID exiger(HttpServletRequest requete, EtapeConnexion etape) {
        HttpSession session = requete.getSession(false);
        Partielle partielle = session == null ? null : (Partielle) session.getAttribute(ATTRIBUT_PARTIELLE);
        if (partielle == null || partielle.etape() != etape || !horloge.instant().isBefore(partielle.expireLe())) {
            throw new NonAuthentifieException("Votre session a expiré. Reconnectez-vous.");
        }
        return partielle.utilisateurId();
    }

    void fermer(HttpServletRequest requete) {
        HttpSession session = requete.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
