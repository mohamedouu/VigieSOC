package ma.vigiesoc.demande;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import ma.vigiesoc.incident.ChampModifiable;
import ma.vigiesoc.incident.PersonneDto;

/** Le motif d'un refus est toujours visible par le déclarant (RG-14) ; le décideur est absent de la vue limitée. */
public record DemandeDto(UUID id, ChampModifiable champ, String ancienneValeur, String nouvelleValeur,
                         String justification, StatutDemande statut, String motifRefus, Instant dateDemande,
                         Instant dateDecision, PersonneDto demandeur,
                         @JsonInclude(JsonInclude.Include.NON_NULL) PersonneDto decideur) {

    static DemandeDto de(DemandeModification d, boolean voitAnalyse) {
        return new DemandeDto(d.getId(), d.getChamp(), d.getAncienneValeur(), d.getNouvelleValeur(),
                d.getJustification(), d.getStatut(), d.getMotifRefus(), d.getDateDemande(), d.getDateDecision(),
                PersonneDto.de(d.getDemandeur()), voitAnalyse ? PersonneDto.de(d.getDecideur()) : null);
    }
}
