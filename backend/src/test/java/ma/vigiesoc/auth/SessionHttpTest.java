package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.context.WebApplicationContext;

import ma.vigiesoc.ClientHttp;
import ma.vigiesoc.TestIntegration;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/** ES-04 et ES-08, vérifiés sur le vrai serveur HTTP : cookies, jeton CSRF et durée de session. */
class SessionHttpTest extends TestIntegration {

    @LocalServerPort
    private int port;
    @Autowired
    private WebApplicationContext contexte;

    @Test
    void cookies_protegesEtJetonCsrfExige() {
        Utilisateur compte = creerCompte("DECLARANT", NiveauClassification.INTERNE);
        String corps = "{\"identifiant\":\"%s\",\"motDePasse\":\"%s\"}".formatted(compte.getIdentifiant(), MDP);
        assertThat(new ClientHttp(port).post("/api/auth/connexion", corps).statusCode()).isEqualTo(403); // sans jeton

        ClientHttp navigateur = new ClientHttp(port);
        navigateur.get("/actuator/health");
        assertThat(navigateur.attributsDuCookie("XSRF-TOKEN")).contains("Secure", "SameSite=Strict")
                .doesNotContain("HttpOnly");

        HttpResponse<String> connexion = navigateur.post("/api/auth/connexion", corps);
        assertThat(connexion.statusCode()).isEqualTo(200);
        assertThat(connexion.body()).isEqualTo("{\"etape\":\"ENROLER_MFA\"}");
        assertThat(navigateur.attributsDuCookie("VIGIESOC_SESSION"))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/");
        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(401);
    }

    @Test
    void postSansJetonCsrf_403_memeConnecte() throws Exception {
        Utilisateur admin = creerCompte("ADMINISTRATEUR", null);
        mvc.perform(post("/api/utilisateurs").contentType(MediaType.APPLICATION_JSON).content("{}")
                .sessionAttr(ContexteSecuriteRepository.ATTRIBUT_UTILISATEUR, admin.getId()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/connexion").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void session_expireApres30MinutesDInactivite() {
        assertThat(contexte.getServletContext().getSessionTimeout()).isEqualTo(30);
    }
}
