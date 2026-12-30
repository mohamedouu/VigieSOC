package ma.vigiesoc.commun;

/** Action impossible dans l'état actuel (réponse 409). Le message est montré à l'utilisateur. */
public class ConflitException extends RuntimeException {

    public ConflitException(String message) {
        super(message);
    }
}
