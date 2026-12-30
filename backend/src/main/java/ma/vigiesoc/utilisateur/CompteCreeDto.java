package ma.vigiesoc.utilisateur;

/** Le mot de passe temporaire est montré une seule fois, dans cette réponse. */
public record CompteCreeDto(UtilisateurDto utilisateur, String motDePasseTemporaire) {

    /** Jamais de mot de passe dans les journaux. */
    @Override
    public String toString() {
        return "CompteCreeDto[utilisateur=" + utilisateur + "]";
    }
}
