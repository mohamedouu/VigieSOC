package ma.vigiesoc.incident;

public record TechniqueDto(String identifiant, String nom) {

    public static TechniqueDto de(TechniqueMitre t) {
        return t == null ? null : new TechniqueDto(t.getIdentifiant(), t.getNom());
    }
}
