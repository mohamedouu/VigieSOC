package ma.vigiesoc.auth;

import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;

import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/** Attributs du sujet pour le contrôle d'accès, relus en base à chaque requête. */
public record UtilisateurConnecte(UUID id, String identifiant, String nomComplet, String role, String libelleRole,
                                  NiveauClassification habilitation, Set<String> permissions)
        implements AuthenticatedPrincipal {

    public static UtilisateurConnecte de(Utilisateur u) {
        return new UtilisateurConnecte(u.getId(), u.getIdentifiant(), u.getNomComplet(), u.getRole().getCode(),
                u.getRole().getLibelle(), u.getHabilitation(), u.getRole().getCodesPermissions());
    }

    /** L'utilisateur de la requête en cours : le même que celui vérifié par @PreAuthorize. */
    public static UtilisateurConnecte actuel() {
        return (UtilisateurConnecte) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }

    public boolean peut(String permission) {
        return permissions.contains(permission);
    }

    @Override
    public String getName() {
        return identifiant;
    }
}
