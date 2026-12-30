package ma.vigiesoc.incident;

import java.util.UUID;

import ma.vigiesoc.commun.NiveauClassification;

/** Analyste à qui l'incident peut être confié (écran « Assigner »). */
public record AnalysteDto(UUID id, String nomComplet, NiveauClassification habilitation, long incidentsOuverts) {
}
