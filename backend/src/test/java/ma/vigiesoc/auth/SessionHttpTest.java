package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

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

    // --- BF-28 : la réinitialisation d'un compte ferme ses sessions ouvertes ---

    @Test
    void reinitialisation_fermeLaSessionDejaOuverte() throws Exception {
        Utilisateur analyste = compteEnrole();
        ClientHttp navigateur = connecter(analyste);
        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(200);

        horloge.avancer(Duration.ofSeconds(1));
        reinitialiser(analyste);

        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(401);
        assertThat(navigateur.get("/api/incidents").statusCode()).isEqualTo(401);
    }

    /** La session partielle (mot de passe accepté, code attendu) échoue d'elle-même : le secret est effacé. */
    @Test
    void reinitialisation_rendLaSessionPartielleInutile() throws Exception {
        Utilisateur analyste = compteEnrole();
        ClientHttp navigateur = new ClientHttp(port);
        navigateur.get("/actuator/health");
        assertThat(navigateur.post("/api/auth/connexion", corps(analyste, MDP)).body()).contains("CODE_MFA");

        reinitialiser(analyste);

        assertThat(navigateur.post("/api/auth/mfa/verification", code(analyste.getSecretTotp())).statusCode())
                .isEqualTo(401);
        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(401);
    }

    @Test
    void reinitialisation_neFermePasUneSessionOuverteApres() throws Exception {
        Utilisateur analyste = compteEnrole();
        String motDePasse = reinitialiser(analyste);

        ClientHttp navigateur = new ClientHttp(port);
        navigateur.get("/actuator/health");
        assertThat(navigateur.post("/api/auth/connexion", corps(analyste, motDePasse)).body())
                .contains("CHANGER_MOT_DE_PASSE");
        assertThat(navigateur.post("/api/auth/mot-de-passe", "{\"nouveauMotDePasse\":\"une phrase bien a moi\"}")
                .body()).contains("ENROLER_MFA");
        String cle = JsonPath.read(navigateur.post("/api/auth/mfa/enrolement", "").body(), "$.secret");
        assertThat(navigateur.post("/api/auth/mfa/activation", code(cle)).statusCode()).isEqualTo(204);

        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(200);
        horloge.avancer(Duration.ofMinutes(1));
        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(200);
    }

    private Utilisateur compteEnrole() {
        Utilisateur compte = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
        compte.preparerMfa(Totp.genererSecret());
        compte.activerMfa();
        return utilisateurs.save(compte);
    }

    /** Connexion complète par HTTP : mot de passe puis code TOTP. */
    private ClientHttp connecter(Utilisateur compte) {
        ClientHttp navigateur = new ClientHttp(port);
        navigateur.get("/actuator/health");
        assertThat(navigateur.post("/api/auth/connexion", corps(compte, MDP)).body()).contains("CODE_MFA");
        assertThat(navigateur.post("/api/auth/mfa/verification", code(compte.getSecretTotp())).statusCode())
                .isEqualTo(204);
        return navigateur;
    }

    private String reinitialiser(Utilisateur compte) throws Exception {
        Utilisateur admin = creerCompte("ADMINISTRATEUR", null);
        String reponse = mvc.perform(post("/api/utilisateurs/" + compte.getId() + "/reinitialisation")
                .with(connecte(admin))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.motDePasseTemporaire");
    }

    private String code(String secret) {
        return "{\"code\":\"%s\"}".formatted(Totp.code(secret, Totp.pas(horloge.instant())));
    }

    private static String corps(Utilisateur compte, String motDePasse) {
        return "{\"identifiant\":\"%s\",\"motDePasse\":\"%s\"}".formatted(compte.getIdentifiant(), motDePasse);
    }
}
