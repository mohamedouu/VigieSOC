package ma.vigiesoc.auth;

import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.DeclarationRequete;

@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final ConnexionService service;
    private final SessionConnexion sessions;

    AuthController(ConnexionService service, SessionConnexion sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    /** Un caractère Unicode compte parfois double pour @Size : la limite exacte est vérifiée par MotsDePasse. */
    private static final int MOT_DE_PASSE_MAX = 2 * MotsDePasse.LONGUEUR_MAX;

    record ConnexionRequete(@NotBlank @Size(max = 50) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String identifiant,
                            @NotNull @Size(min = 1, max = MOT_DE_PASSE_MAX) String motDePasse) {
        @Override
        public String toString() {
            return "ConnexionRequete[masqué]";
        }
    }

    record MotDePasseRequete(@NotNull @Size(min = 1, max = MOT_DE_PASSE_MAX) String nouveauMotDePasse) {
        @Override
        public String toString() {
            return "MotDePasseRequete[masqué]";
        }
    }

    record CodeRequete(@NotNull @Pattern(regexp = "[0-9]{6}", message = "Le code contient 6 chiffres.") String code) {
        @Override
        public String toString() {
            return "CodeRequete[masqué]";
        }
    }

    record EtapeDto(EtapeConnexion etape) {
    }

    record MoiDto(UUID id, String identifiant, String nomComplet, String role, String libelleRole,
                  NiveauClassification habilitation, Set<String> permissions) {
    }

    @PostMapping("/connexion")
    EtapeDto connexion(@Valid @RequestBody ConnexionRequete demande, HttpServletRequest requete) {
        ConnexionService.MotDePasseAccepte accepte = service
                .verifierMotDePasse(demande.identifiant(), demande.motDePasse())
                .orElseThrow(() -> new NonAuthentifieException("Identifiant ou mot de passe incorrect."));
        sessions.ouvrirPartielle(requete, accepte.utilisateurId(), accepte.etape());
        return new EtapeDto(accepte.etape());
    }

    @PostMapping("/mot-de-passe")
    EtapeDto changerMotDePasse(@Valid @RequestBody MotDePasseRequete demande, HttpServletRequest requete) {
        UUID utilisateurId = sessions.exiger(requete, EtapeConnexion.CHANGER_MOT_DE_PASSE);
        EtapeConnexion suivante = service.changerMotDePasse(utilisateurId, demande.nouveauMotDePasse());
        sessions.ouvrirPartielle(requete, utilisateurId, suivante);
        return new EtapeDto(suivante);
    }

    @PostMapping("/mfa/enrolement")
    ConnexionService.Enrolement enrolerMfa(HttpServletRequest requete) {
        return service.enrolerMfa(sessions.exiger(requete, EtapeConnexion.ENROLER_MFA));
    }

    @PostMapping("/mfa/activation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void activerMfa(@Valid @RequestBody CodeRequete demande, HttpServletRequest requete, HttpServletResponse reponse) {
        terminer(EtapeConnexion.ENROLER_MFA, demande.code(), requete, reponse);
    }

    @PostMapping("/mfa/verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifierMfa(@Valid @RequestBody CodeRequete demande, HttpServletRequest requete, HttpServletResponse reponse) {
        terminer(EtapeConnexion.CODE_MFA, demande.code(), requete, reponse);
    }

    private void terminer(EtapeConnexion etape, String code, HttpServletRequest requete, HttpServletResponse reponse) {
        UUID utilisateurId = sessions.exiger(requete, etape);
        ConnexionService.ResultatCode resultat = service.verifierCode(utilisateurId, etape, code);
        if (resultat == ConnexionService.ResultatCode.ACCEPTE) {
            sessions.ouvrirComplete(requete, reponse, utilisateurId);
            return;
        }
        if (resultat == ConnexionService.ResultatCode.VERROUILLE) {
            sessions.fermer(requete);
        }
        throw new NonAuthentifieException("Code invalide.");
    }

    /** Ferme aussi une session partielle (« Revenir à la connexion »). */
    @PostMapping("/deconnexion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deconnexion(@AuthenticationPrincipal UtilisateurConnecte connecte, HttpServletRequest requete) {
        if (connecte != null) {
            service.deconnecter();
        }
        sessions.fermer(requete);
    }

    @GetMapping("/moi")
    MoiDto moi(@AuthenticationPrincipal UtilisateurConnecte u) {
        return new MoiDto(u.id(), u.identifiant(), u.nomComplet(), u.role(), u.libelleRole(), u.habilitation(),
                new TreeSet<>(u.permissions()));
    }
}
