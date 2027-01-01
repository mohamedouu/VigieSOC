package ma.vigiesoc.auth;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpRequestResponseHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/**
 * La session garde seulement l'identifiant technique de l'utilisateur. Rôle, permissions, habilitation et état du
 * compte sont relus en base à chaque requête : un changement prend effet à la requête suivante.
 */
@Component
public class ContexteSecuriteRepository implements SecurityContextRepository {

    /** Présent seulement après la réussite de la MFA (règle A6). */
    public static final String ATTRIBUT_UTILISATEUR = "vigiesoc.utilisateurId";
    /**
     * Instant où la MFA a été réussie : une réinitialisation du compte (BF-28) ferme toute session ouverte avant. La
     * date de création de la session ne convient pas : une session anonyme antérieure sert ensuite à se reconnecter.
     */
    public static final String ATTRIBUT_CONNECTE_LE = "vigiesoc.connecteLe";

    private final UtilisateurRepository utilisateurs;

    ContexteSecuriteRepository(UtilisateurRepository utilisateurs) {
        this.utilisateurs = utilisateurs;
    }

    @Override
    @SuppressWarnings("deprecation") // méthode encore abstraite dans l'interface ; appelée par loadDeferredContext
    public SecurityContext loadContext(HttpRequestResponseHolder echange) {
        SecurityContext contexte = SecurityContextHolder.createEmptyContext();
        HttpSession session = echange.getRequest().getSession(false);
        UUID id = session == null ? null : (UUID) session.getAttribute(ATTRIBUT_UTILISATEUR);
        if (id != null) {
            Instant connecteLe = (Instant) session.getAttribute(ATTRIBUT_CONNECTE_LE);
            utilisateurs.chercherActifAvecDroits(id)
                    .filter(compte -> !compte.sessionFermee(connecteLe))
                    .map(UtilisateurConnecte::de).ifPresentOrElse(
                            connecte -> contexte.setAuthentication(authentifier(connecte)),
                            session::invalidate); // compte désactivé ou réinitialisé pendant sa session
        }
        return contexte;
    }

    public static Authentication authentifier(UtilisateurConnecte connecte) {
        return UsernamePasswordAuthenticationToken.authenticated(connecte, null,
                AuthorityUtils.createAuthorityList(connecte.permissions()));
    }

    @Override
    public void saveContext(SecurityContext contexte, HttpServletRequest requete, HttpServletResponse reponse) {
        if (contexte.getAuthentication() != null
                && contexte.getAuthentication().getPrincipal() instanceof UtilisateurConnecte connecte) {
            requete.getSession().setAttribute(ATTRIBUT_UTILISATEUR, connecte.id());
        }
    }

    @Override
    public boolean containsContext(HttpServletRequest requete) {
        HttpSession session = requete.getSession(false);
        return session != null && session.getAttribute(ATTRIBUT_UTILISATEUR) != null;
    }
}
