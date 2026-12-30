package ma.vigiesoc.commun;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;

/** En-tête du contrat d'API (docs/api/openapi.json), servi seulement avec le profil « dev ». */
@Configuration
@Profile("dev")
class ContratApi {

    @Bean
    OpenAPI contrat() {
        return new OpenAPI().servers(List.of(new Server().url("/"))).info(new Info().title("API VigieSOC").version("1")
                .description("Session par cookie. Toute requête POST ou PATCH renvoie la valeur du cookie XSRF-TOKEN "
                        + "dans l'en-tête X-XSRF-TOKEN. Les erreurs suivent la RFC 9457 (application/problem+json) : "
                        + "400 donnée invalide, 401 non connecté, 403 refusé, 404 introuvable ou interdit, "
                        + "409 incompatible avec l'état actuel."));
    }
}
