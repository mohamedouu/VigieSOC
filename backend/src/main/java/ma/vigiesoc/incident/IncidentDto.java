package ma.vigiesoc.incident;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import ma.vigiesoc.commun.NiveauClassification;

/**
 * Détail d'un incident. Tout ce que le SOC ajoute est dans « analyse » : si l'habilitation du déclarant est
 * insuffisante, ce bloc est absent du JSON (vue limitée, RG-05).
 */
public record IncidentDto(UUID id, String reference, String titre, String description, String elementsTechniques,
                          CategorieEnisa natureDeclaree, boolean fichiersChiffres,
                          ImpactFonctionnel impactFonctionnel, ImpactInformation impactInformation,
                          SourceIncident source, PersonneDto declarant, StatutIncident statut,
                          Instant dateDeclaration, Instant dateResolution, Instant dateCloture,
                          Instant derniereActivite, List<CommentaireDto> commentaires, List<EvenementDto> chronologie,
                          @JsonInclude(JsonInclude.Include.NON_NULL) AnalyseDto analyse) {

    public record AnalyseDto(CategorieEnisa categorie, Gravite gravite, NiveauClassification classification,
                             Recuperabilite recuperabilite, List<TechniqueDto> techniques, PersonneDto analyste,
                             PersonneDto resoluPar, PersonneDto cloturePar, Instant escaladeLe, String compteRendu,
                             String motifRejet, List<IndicateurDto> indicateurs) {
    }

    public record CommentaireDto(UUID id, PersonneDto auteur, String contenu, Instant date) {
    }

    public record IndicateurDto(String type, String valeur) {
    }

    /** Auteur et valeurs sont absents de la vue limitée. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EvenementDto(TypeEvenement type, Instant date, String description, PersonneDto auteur,
                               String valeurAvant, String valeurApres) {
    }
}
