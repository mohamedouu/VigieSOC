package ma.vigiesoc.incident;

import java.util.Set;

/** RG-01 : Nouveau, Qualifié, Assigné, En cours, Résolu, Clôturé ; ou Qualifié, Rejeté. */
public enum StatutIncident {
    NOUVEAU("Nouveau"), QUALIFIE("Qualifié"), ASSIGNE("Assigné"), EN_COURS("En cours"), RESOLU("Résolu"),
    CLOTURE("Clôturé"), REJETE("Rejeté");

    /** RG-03 : plus rien ne change dans ces deux statuts. */
    public static final Set<StatutIncident> TERMINES = Set.of(CLOTURE, REJETE);
    /** Statuts où un analyste travaille sur l'incident (RG-02, RG-19). */
    public static final Set<StatutIncident> EN_TRAITEMENT = Set.of(ASSIGNE, EN_COURS);

    private final String libelle;

    StatutIncident(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
