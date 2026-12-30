package ma.vigiesoc.commun;

/** Donnée refusée par une règle de saisie (réponse 400). Le message est montré à l'utilisateur. */
public class DonneeInvalideException extends RuntimeException {

    public DonneeInvalideException(String message) {
        super(message);
    }
}
