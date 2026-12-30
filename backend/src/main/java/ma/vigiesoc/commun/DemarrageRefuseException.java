package ma.vigiesoc.commun;

/** La configuration n'est pas sûre : l'application ne démarre pas. */
public class DemarrageRefuseException extends RuntimeException {

    public DemarrageRefuseException(String message) {
        super(message);
    }
}
