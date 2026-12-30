package ma.vigiesoc.commun;

import java.util.Arrays;
import java.util.List;

/** Niveaux du moins au plus sensible : l'ordre de déclaration est l'ordre de comparaison (règle A1). */
public enum NiveauClassification {
    PUBLIC("Public"), INTERNE("Interne"), CONFIDENTIEL("Confidentiel"), SECRET("Secret");

    private final String libelle;

    NiveauClassification(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }

    /** Vrai si une habilitation de ce niveau permet de lire une donnée classée « classification ». */
    public boolean couvre(NiveauClassification classification) {
        return compareTo(classification) >= 0;
    }

    /** Niveaux lisibles avec cette habilitation ; liste vide sans habilitation. */
    public static List<NiveauClassification> lisiblesAvec(NiveauClassification habilitation) {
        return Arrays.stream(values()).filter(n -> habilitation != null && habilitation.couvre(n)).toList();
    }
}
