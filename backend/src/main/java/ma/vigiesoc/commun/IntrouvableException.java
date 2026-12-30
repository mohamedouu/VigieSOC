package ma.vigiesoc.commun;

/** Objet inexistant (réponse 404). Le message est montré à l'utilisateur. */
public class IntrouvableException extends RuntimeException {

    public IntrouvableException(String message) {
        super(message);
    }
}
