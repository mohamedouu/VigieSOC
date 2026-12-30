package ma.vigiesoc.utilisateur;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.DeclarationRequete;

public record CreationCompteRequete(
        @NotBlank @Size(max = 100) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String nomComplet,
        @NotNull @Pattern(regexp = "[a-z0-9][a-z0-9._-]{2,49}",
                message = "3 à 50 caractères : lettres minuscules sans accent, chiffres, point, tiret ou souligné")
        String identifiant,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 30) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String role,
        NiveauClassification habilitation) {
}
