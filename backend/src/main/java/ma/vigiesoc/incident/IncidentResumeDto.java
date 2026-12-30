package ma.vigiesoc.incident;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import ma.vigiesoc.commun.NiveauClassification;

/** Une ligne de la liste. Le bloc « analyse » est absent quand l'habilitation est insuffisante (RG-05). */
public record IncidentResumeDto(UUID id, String reference, String titre, StatutIncident statut,
                                Instant dateDeclaration, Instant derniereActivite,
                                @JsonInclude(JsonInclude.Include.NON_NULL) AnalyseResumeDto analyse) {

    public record AnalyseResumeDto(CategorieEnisa categorie, Gravite gravite, NiveauClassification classification,
                                   PersonneDto analyste, boolean escalade) {
    }

    public static IncidentResumeDto de(Incident i, boolean voitAnalyse) {
        return new IncidentResumeDto(i.getId(), i.getReference(), i.getTitre(), i.getStatut(), i.getDateDeclaration(),
                i.getDerniereActivite(), voitAnalyse ? new AnalyseResumeDto(i.getCategorie(), i.getGravite(),
                        i.getClassification(), PersonneDto.de(i.getAnalyste()), i.getEscaladeLe() != null) : null);
    }
}
