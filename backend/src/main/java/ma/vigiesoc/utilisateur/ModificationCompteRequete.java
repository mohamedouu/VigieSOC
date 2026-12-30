package ma.vigiesoc.utilisateur;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.DeclarationRequete;

/** Un champ absent (null) n'est pas modifié. */
public record ModificationCompteRequete(
        @Size(max = 100) @Pattern(regexp = "(?=.*\\S)" + DeclarationRequete.UNE_LIGNE,
                message = "doit tenir sur une seule ligne et ne pas être vide") String nomComplet,
        @Email @Size(min = 1, max = 254) String email,
        @Size(max = 30) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String role,
        NiveauClassification habilitation,
        Boolean actif) {
}
