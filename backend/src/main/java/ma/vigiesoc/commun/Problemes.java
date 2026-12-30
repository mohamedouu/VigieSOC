package ma.vigiesoc.commun;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/** Erreurs au format ProblemDetail (RFC 9457), en français et sans détail technique (ES-13). */
public final class Problemes {

    /** Adresse constante : la réponse ne répète pas l'identifiant demandé, deux refus 404 sont donc identiques. */
    private static final URI INSTANCE = URI.create("/api");

    private Problemes() {
    }

    public static ProblemDetail creer(HttpStatus statut, String detail) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, detail);
        probleme.setTitle(titre(statut));
        probleme.setInstance(INSTANCE);
        return probleme;
    }

    /** Pour les refus décidés par les filtres de sécurité, avant les contrôleurs. */
    public static void ecrire(HttpServletResponse reponse, JsonMapper json, HttpStatus statut, String detail)
            throws IOException {
        reponse.setStatus(statut.value());
        reponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        reponse.setCharacterEncoding(StandardCharsets.UTF_8.name());
        reponse.getWriter().write(json.writeValueAsString(creer(statut, detail)));
    }

    private static String titre(HttpStatus statut) {
        return switch (statut) {
            case BAD_REQUEST -> "Donnée invalide";
            case UNAUTHORIZED -> "Authentification requise";
            case FORBIDDEN -> "Accès refusé";
            case NOT_FOUND -> "Introuvable";
            case CONFLICT -> "Action impossible";
            default -> statut.is5xxServerError() ? "Erreur interne" : "Requête refusée";
        };
    }
}
