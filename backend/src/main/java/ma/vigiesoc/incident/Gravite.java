package ma.vigiesoc.incident;

/** De la plus grave à la moins grave : l'ordre de déclaration est l'ordre de priorité. */
public enum Gravite {
    CRITIQUE("Critique"), ELEVEE("Élevée"), MOYENNE("Moyenne"), FAIBLE("Faible"), INFO("Info");

    private final String libelle;

    Gravite(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }
}
