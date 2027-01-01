package ma.vigiesoc.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;

import ma.vigiesoc.TestIntegration;

class SocleTest extends TestIntegration {

    @LocalServerPort
    private int port;

    @Test
    void sante_estPublique_etSansDetail() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    /** ES-07 et ES-14. HSTS n'est envoyé que sur une connexion HTTPS. */
    @Test
    void enTetesDeSecurite() throws Exception {
        mvc.perform(get("/actuator/health").secure(true))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(header().string("Strict-Transport-Security", containsString("max-age=31536000")));
    }

    /** Derrière le frontal Nginx, X-Forwarded-Proto: https vaut une connexion HTTPS : HSTS est envoyé. */
    @Test
    void enTeteTransfere_xForwardedProto_activeHsts() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        URI sante = URI.create("http://localhost:" + port + "/actuator/health");

        HttpResponse<Void> derriereNginx = client.send(HttpRequest.newBuilder(sante)
                .header("X-Forwarded-Proto", "https").build(), BodyHandlers.discarding());
        assertThat(derriereNginx.headers().firstValue("Strict-Transport-Security").orElseThrow())
                .contains("max-age=31536000");

        HttpResponse<Void> direct = client.send(HttpRequest.newBuilder(sante).build(), BodyHandlers.discarding());
        assertThat(direct.headers().firstValue("Strict-Transport-Security")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator", "/actuator/env", "/actuator/beans", "/v3/api-docs", "/inconnu"})
    void autresAdresses_refusees_sansConnexion(String adresse) throws Exception {
        mvc.perform(get(adresse))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Authentification requise"));
    }
}
