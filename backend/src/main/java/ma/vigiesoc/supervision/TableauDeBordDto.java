package ma.vigiesoc.supervision;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

import ma.vigiesoc.audit.ResultatAudit;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.IncidentResumeDto;
import ma.vigiesoc.utilisateur.EtatCompte;

/**
 * Chaque bloc est présent seulement si le rôle a la permission : « incidents » pour INCIDENT_READ, « comptes » pour
 * USER_MANAGE, « journal24h » (refus et échecs des dernières 24 heures) pour AUDIT_READ.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TableauDeBordDto(IncidentsDto incidents, Map<EtatCompte, Long> comptes,
                               Map<ResultatAudit, Long> journal24h) {

    /** Un délai est nul quand aucun incident n'a été résolu pendant la période. */
    public record IncidentsDto(long ouverts, long aAssigner, Instant plusAncienAAssigner, long aCloturer,
                               Long delaiMoyenMinutes, Long delaiMoyenSemainePrecedenteMinutes,
                               List<JourDto> declaresParJour, Map<Gravite, Long> ouvertsParGravite,
                               List<IncidentResumeDto> aTraiter) {
    }

    public record JourDto(LocalDate jour, long nombre) {
    }
}
