package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.ClientHttp;
import ma.vigiesoc.TestIntegration;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/** ES-02, ES-03 et ES-04 : second facteur obligatoire et session régénérée. */
class MfaTest extends TestIntegration {

    @LocalServerPort
    private int port;
    private Utilisateur compte;
    private String secret;

    @BeforeEach
    void compteEnrole() {
        horloge.figer();
        compte = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
        secret = Totp.genererSecret();
        compte.preparerMfa(secret);
        compte.activerMfa();
        compte = utilisateurs.save(compte);
    }

    @Test
    void parcoursComplet_duPremierAdministrateur_parHttp() {
        ClientHttp navigateur = new ClientHttp(port);
        navigateur.get("/actuator/health"); // reçoit le jeton CSRF

        // 1. Mot de passe temporaire
        assertThat(compterAudit("ressource = ? AND action = 'COMPTE_CREE'", "compte " + ADMIN)).isEqualTo(1);
        assertThat(navigateur.post("/api/auth/connexion", "{\"identifiant\":\"%s\",\"motDePasse\":\"%s\"}"
                .formatted(ADMIN, MDP_ADMIN)).body()).contains("CHANGER_MOT_DE_PASSE");
        assertThat(navigateur.post("/api/auth/mfa/enrolement", "").statusCode()).isEqualTo(401); // étape sautée
        // 2. Nouveau mot de passe
        assertThat(navigateur.post("/api/auth/mot-de-passe", "{\"nouveauMotDePasse\":\"une phrase bien a moi\"}").body())
                .contains("ENROLER_MFA");
        // 3. Enrôlement
        HttpResponse<String> enrolement = navigateur.post("/api/auth/mfa/enrolement", "");
        String cle = JsonPath.read(enrolement.body(), "$.secret");
        assertThat((String) JsonPath.read(enrolement.body(), "$.uri"))
                .isEqualTo("otpauth://totp/VigieSOC:" + ADMIN + "?secret=" + cle + "&issuer=VigieSOC");
        assertThat(jdbc.queryForObject("SELECT secret_totp FROM app.utilisateur WHERE identifiant = ?", String.class,
                ADMIN)).doesNotContain(cle); // chiffré en base
        assertThat(navigateur.get("/api/utilisateurs").statusCode()).isEqualTo(401); // toujours aucun droit
        // 4. Activation : la connexion est terminée
        String sessionAvant = navigateur.cookie("VIGIESOC_SESSION");
        String jetonAvant = navigateur.cookie("XSRF-TOKEN");
        assertThat(navigateur.post("/api/auth/mfa/activation", code(cle, 0)).statusCode()).isEqualTo(204);
        assertThat(navigateur.cookie("VIGIESOC_SESSION")).isNotEqualTo(sessionAvant);
        assertThat(navigateur.cookie("XSRF-TOKEN")).isNotEqualTo(jetonAvant);
        // 5. Accès
        assertThat(navigateur.get("/api/auth/moi").body()).contains("\"role\":\"ADMINISTRATEUR\"");
        assertThat(navigateur.get("/api/utilisateurs").statusCode()).isEqualTo(200);
        // 6. L'ancienne session et la session fermée ne servent plus
        assertThat(navigateur.post("/api/auth/deconnexion", "").statusCode()).isEqualTo(204);
        assertThat(navigateur.get("/api/auth/moi").statusCode()).isEqualTo(401);
    }

    @Test
    void codeJuste_connecte_etNeSertQuUneFois() throws Exception {
        MockHttpSession partielle = apresMotDePasse("CODE_MFA");
        ResultActions reussite = verifier(partielle, code(secret, 0)).andExpect(status().isNoContent());

        assertThat(partielle.isInvalid()).isTrue();
        MockHttpSession complete = (MockHttpSession) reussite.andReturn().getRequest().getSession(false);
        assertThat(complete.getId()).isNotEqualTo(partielle.getId());
        assertThat(complete.getAttribute(ContexteSecuriteRepository.ATTRIBUT_UTILISATEUR)).isEqualTo(compte.getId());
        assertThat(compterAudit("acteur = ? AND action = 'LOGIN_SUCCES'", compte.getIdentifiant())).isEqualTo(1);

        verifier(apresMotDePasse("CODE_MFA"), code(secret, 0)).andExpect(status().isUnauthorized()); // rejoué
        horloge.avancer(Duration.ofSeconds(30));
        verifier(apresMotDePasse("CODE_MFA"), code(secret, 0)).andExpect(status().isNoContent());
    }

    @Test
    void codeAncien_ouFutur_refuse() throws Exception {
        MockHttpSession partielle = apresMotDePasse("CODE_MFA");
        verifier(partielle, code(secret, -2)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Code invalide."));
        verifier(partielle, code(secret, 2)).andExpect(status().isUnauthorized());
        verifier(partielle, "{\"code\":\"12345\"}").andExpect(status().isBadRequest());
        verifier(partielle, code(secret, 1)).andExpect(status().isNoContent());
    }

    @Test
    void cinqCodesFaux_verrouillent15Minutes_etFermentLaSession() throws Exception {
        MockHttpSession partielle = apresMotDePasse("CODE_MFA");
        for (int i = 0; i < 5; i++) {
            assertThat(partielle.isInvalid()).isFalse();
            verifier(partielle, code(secret, 100 + i)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.detail").value("Code invalide."));
        }
        assertThat(partielle.isInvalid()).isTrue();
        connexion().andExpect(status().isUnauthorized());
        assertThat(compterAudit("ressource = ? AND action = 'COMPTE_VERROUILLE'", "compte " + compte.getIdentifiant()))
                .isEqualTo(1);

        horloge.avancer(Duration.ofMinutes(15).plusSeconds(1));
        verifier(apresMotDePasse("CODE_MFA"), code(secret, 0)).andExpect(status().isNoContent());
    }

    @Test
    void recommencerLeMotDePasse_neRemetPasLesEchecsMfaAZero() throws Exception {
        for (int i = 0; i < 5; i++) {
            verifier(apresMotDePasse("CODE_MFA"), code(secret, 100 + i)).andExpect(status().isUnauthorized());
        }
        connexion().andExpect(status().isUnauthorized());
    }

    @Test
    void compteDejaEnrole_nObtientPasDeNouveauSecret() throws Exception {
        MockHttpSession partielle = apresMotDePasse("CODE_MFA");
        appeler("/api/auth/mfa/enrolement", partielle, "").andExpect(status().isUnauthorized());
        appeler("/api/auth/mfa/activation", partielle, code(secret, 0)).andExpect(status().isUnauthorized());
    }

    @Test
    void deuxEnrolementsEnParallele_leSecondEstBloqueApresLActivation() throws Exception {
        compte = creerCompte("ANALYSTE", NiveauClassification.INTERNE);
        MockHttpSession premiere = apresMotDePasse("ENROLER_MFA");
        MockHttpSession seconde = apresMotDePasse("ENROLER_MFA");
        appeler("/api/auth/mfa/activation", premiere, "{\"code\":\"000000\"}").andExpect(status().isUnauthorized());
        String cle = JsonPath.read(appeler("/api/auth/mfa/enrolement", premiere, "").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.secret");
        appeler("/api/auth/mfa/activation", premiere, code(cle, 0)).andExpect(status().isNoContent());

        appeler("/api/auth/mfa/enrolement", seconde, "").andExpect(status().isUnauthorized());
        assertThat(utilisateurs.findById(compte.getId()).orElseThrow().getSecretTotp()).isEqualTo(cle);
    }

    private String code(String cle, int decalage) {
        return "{\"code\":\"%s\"}".formatted(Totp.code(cle, Totp.pas(horloge.instant()) + decalage));
    }

    private ResultActions connexion() throws Exception {
        return mvc.perform(post("/api/auth/connexion").with(jetonCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifiant\":\"%s\",\"motDePasse\":\"%s\"}".formatted(compte.getIdentifiant(), MDP)));
    }

    private MockHttpSession apresMotDePasse(String etapeAttendue) throws Exception {
        return (MockHttpSession) connexion().andExpect(status().isOk())
                .andExpect(jsonPath("$.etape").value(etapeAttendue)).andReturn().getRequest().getSession(false);
    }

    private ResultActions verifier(MockHttpSession session, String corps) throws Exception {
        return appeler("/api/auth/mfa/verification", session, corps);
    }

    private ResultActions appeler(String adresse, MockHttpSession session, String corps) throws Exception {
        return mvc.perform(post(adresse).session(session).with(jetonCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content(corps));
    }
}
