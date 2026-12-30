package ma.vigiesoc.commun;

import java.util.Map;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.servlet.http.HttpServletRequest;
import ma.vigiesoc.acces.AccesRefuseException;
import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.audit.ResultatAudit;
import ma.vigiesoc.auth.NonAuthentifieException;

/** Traduit chaque erreur en réponse HTTP, en français et sans détail technique (ES-13). */
@RestControllerAdvice
class GestionErreurs extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GestionErreurs.class);

    private final JournalAudit journal;

    GestionErreurs(JournalAudit journal) {
        this.journal = journal;
    }

    /** RBAC : le rôle n'a pas la permission demandée. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail accesRefuse(HttpServletRequest requete) {
        journal.enregistrerSeul(ActionAudit.ACCES_REFUSE, tronquer(requete.getMethod() + " " + requete.getRequestURI()),
                ResultatAudit.REFUS, "permission absente");
        return Problemes.creer(HttpStatus.FORBIDDEN, "Votre rôle ne permet pas cette action.");
    }

    /** ABAC : même réponse 404 pour un incident interdit et pour un incident qui n'existe pas. */
    @ExceptionHandler(AccesRefuseException.class)
    ProblemDetail accesRefuseParRegle(AccesRefuseException e) {
        journal.enregistrerSeul(e.getAction(), e.getRessource(), ResultatAudit.REFUS, "règle " + e.getRegle());
        return e.isLisible()
                ? Problemes.creer(HttpStatus.FORBIDDEN, "Vous n'avez pas le droit de faire cette action.")
                : Problemes.creer(HttpStatus.NOT_FOUND, "Cet incident n'existe pas ou vous n'y avez pas accès.");
    }

    @ExceptionHandler(NonAuthentifieException.class)
    ProblemDetail nonAuthentifie(NonAuthentifieException e) {
        return Problemes.creer(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(IntrouvableException.class)
    ProblemDetail introuvable(IntrouvableException e) {
        return Problemes.creer(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ConflitException.class)
    ProblemDetail conflit(ConflitException e) {
        return Problemes.creer(HttpStatus.CONFLICT, e.getMessage());
    }

    /** Verrou optimiste : quelqu'un d'autre a modifié la même donnée en même temps. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ProblemDetail modificationSimultanee() {
        return Problemes.creer(HttpStatus.CONFLICT,
                "Cette donnée vient d'être modifiée par quelqu'un d'autre. Rechargez la page et recommencez.");
    }

    /** Dernière barrière : une contrainte de la base a refusé l'écriture (doublon, RG-13…). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail contrainteDeLaBase(DataIntegrityViolationException e) {
        LOG.warn("Écriture refusée par une contrainte de la base", e);
        return Problemes.creer(HttpStatus.CONFLICT, "Cette action est incompatible avec les données actuelles.");
    }

    @ExceptionHandler(DonneeInvalideException.class)
    ProblemDetail donneeInvalide(DonneeInvalideException e) {
        return Problemes.creer(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** Le détail technique va dans les journaux du serveur, jamais dans la réponse. */
    @ExceptionHandler(Exception.class)
    ProblemDetail erreurInattendue(Exception e) {
        LOG.error("Erreur inattendue", e);
        return Problemes.creer(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders entetes, HttpStatusCode statut, WebRequest requete) {
        Map<String, String> erreurs = new TreeMap<>();
        for (FieldError erreur : e.getBindingResult().getFieldErrors()) {
            // Valeur hors liste : le message de Spring contient des noms de classes Java
            erreurs.putIfAbsent(erreur.getField(), erreur.isBindingFailure() ? "Valeur invalide."
                    : erreur.getDefaultMessage());
        }
        ProblemDetail probleme = Problemes.creer(HttpStatus.BAD_REQUEST, "Certaines données sont absentes ou invalides.");
        probleme.setProperty("erreurs", erreurs);
        return ResponseEntity.badRequest().body(probleme);
    }

    /** Erreurs détectées par Spring MVC (corps illisible, paramètre invalide, adresse inconnue…). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object corps, HttpHeaders entetes,
            HttpStatusCode statut, WebRequest requete) {
        HttpStatus code = HttpStatus.valueOf(statut.value());
        if (code.is5xxServerError()) {
            LOG.error("Erreur inattendue", e);
        }
        String detail = switch (code) {
            case BAD_REQUEST -> "La requête contient une donnée absente ou invalide.";
            case NOT_FOUND -> "Cette adresse n'existe pas.";
            case METHOD_NOT_ALLOWED -> "Cette méthode n'est pas acceptée à cette adresse.";
            case UNSUPPORTED_MEDIA_TYPE, NOT_ACCEPTABLE -> "Seul le format JSON est accepté.";
            default -> code.is5xxServerError() ? "Une erreur interne est survenue." : "La requête est refusée.";
        };
        return ResponseEntity.status(code).headers(entetes).body(Problemes.creer(code, detail));
    }

    private static String tronquer(String texte) {
        return texte.length() <= 200 ? texte : texte.substring(0, 200);
    }
}
