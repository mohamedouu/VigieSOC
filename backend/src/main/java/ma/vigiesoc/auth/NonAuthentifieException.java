package ma.vigiesoc.auth;

/** Connexion refusée ou étape de connexion absente (réponse 401). Le message est montré à l'utilisateur. */
public class NonAuthentifieException extends RuntimeException {

    NonAuthentifieException(String message) {
        super(message);
    }
}
