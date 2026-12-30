package ma.vigiesoc.incident;

/**
 * Types d'événements de la chronologie. La phrase neutre est montrée au déclarant qui n'a pas l'habilitation
 * (vue limitée, RG-05) ; un type sans phrase neutre ne lui est jamais montré.
 */
public enum TypeEvenement {
    DECLARATION("L'incident a été déclaré"),
    DEMARRAGE("Le traitement a démarré"),
    RESOLUTION("L'incident a été résolu"),
    CLOTURE("L'incident a été clôturé"),
    REJET("L'incident a été rejeté"),
    DEMANDE("Une modification a été demandée"),
    DEMANDE_ACCEPTEE("La demande de modification a été acceptée"),
    DEMANDE_REFUSEE("La demande de modification a été refusée"),
    PROPOSITION_RECALCULEE(null),
    QUALIFICATION(null),
    A_REEVALUER(null),
    AFFECTATION(null),
    REAFFECTATION(null),
    ESCALADE(null),
    RECLASSEMENT(null),
    COMMENTAIRE(null),
    INDICATEUR(null);

    private final String phraseNeutre;

    TypeEvenement(String phraseNeutre) {
        this.phraseNeutre = phraseNeutre;
    }

    public String getPhraseNeutre() {
        return phraseNeutre;
    }
}
