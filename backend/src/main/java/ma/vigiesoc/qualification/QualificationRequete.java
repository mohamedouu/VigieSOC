package ma.vigiesoc.qualification;

import java.util.Set;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.DeclarationRequete;
import ma.vigiesoc.incident.Gravite;

/** Valeurs validées par le SOC. La justification est obligatoire si une valeur diffère de la proposition (RG-15). */
public record QualificationRequete(@NotNull CategorieEnisa categorie, @NotNull Gravite gravite,
                                   @NotNull NiveauClassification classification,
                                   @NotNull @Size(max = 20)
                                   Set<@NotNull @Size(max = 12) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String> techniques,
                                   @Size(max = 1000) String justification) {
}
