package ma.vigiesoc.incident;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Déclaration d'un incident (BF-06). Une valeur hors liste est refusée. */
public record DeclarationRequete(
        @NotBlank @Size(max = TITRE_MAX) @Pattern(regexp = UNE_LIGNE, message = "Le titre tient sur une seule ligne.")
        String titre,
        @NotBlank @Size(max = TEXTE_MAX) String description,
        @Size(max = TEXTE_MAX) String elementsTechniques,
        @NotNull CategorieEnisa natureDeclaree,
        Boolean fichiersChiffres,
        @NotNull ImpactFonctionnel impactFonctionnel,
        @NotNull ImpactInformation impactInformation) {

    public static final int TITRE_MAX = 150;
    public static final int TEXTE_MAX = 5000;
    /** Aucun caractère de contrôle (retour à la ligne, caractère nul…). */
    public static final String UNE_LIGNE = "\\P{Cntrl}*";
}
