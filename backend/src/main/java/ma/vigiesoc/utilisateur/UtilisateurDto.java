package ma.vigiesoc.utilisateur;

import java.time.Instant;
import java.util.UUID;

import ma.vigiesoc.commun.NiveauClassification;

public record UtilisateurDto(UUID id, String identifiant, String nomComplet, String email, String role,
                             String libelleRole, NiveauClassification habilitation, boolean mfaActive,
                             EtatCompte etat) {

    static UtilisateurDto de(Utilisateur u, Instant maintenant) {
        EtatCompte etat = !u.isActif() ? EtatCompte.DESACTIVE
                : u.estVerrouille(maintenant) ? EtatCompte.VERROUILLE : EtatCompte.ACTIF;
        return new UtilisateurDto(u.getId(), u.getIdentifiant(), u.getNomComplet(), u.getEmail(),
                u.getRole().getCode(), u.getRole().getLibelle(), u.getHabilitation(), u.isMfaActive(), etat);
    }
}
