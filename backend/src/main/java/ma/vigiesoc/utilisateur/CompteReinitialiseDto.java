package ma.vigiesoc.utilisateur;

/** Le nouveau mot de passe temporaire est montré une seule fois, dans cette réponse (BF-28). */
public record CompteReinitialiseDto(String motDePasseTemporaire) {

    /** Jamais de mot de passe dans les journaux. */
    @Override
    public String toString() {
        return "CompteReinitialiseDto[masqué]";
    }
}
