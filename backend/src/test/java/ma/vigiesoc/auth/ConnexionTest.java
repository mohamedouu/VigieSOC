package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import ma.vigiesoc.TestIntegration;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/** ES-01, ES-03 (scénario S3), ES-04 et ES-19. */
class ConnexionTest extends TestIntegration {

    @Autowired
    private ConnexionService service;
    private Utilisateur compte;

    @BeforeEach
    void compte() {
        compte = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
    }

    @Test
    void lesQuatreEchecs_donnentExactementLaMemeReponse() throws Exception {
        Utilisateur verrouille = creerCompte("ANALYSTE", NiveauClassification.INTERNE);
        for (int i = 0; i < 5; i++) {
            connexion(verrouille.getIdentifiant(), "mauvais mot de passe");
        }
        Utilisateur desactive = creerCompte("ANALYSTE", NiveauClassification.INTERNE);
        jdbc.update("UPDATE app.utilisateur SET actif = false WHERE id = ?", desactive.getId());

        List<String> corps = new ArrayList<>();
        for (String[] essai : new String[][] {
                {"personne", MDP},                         // identifiant inconnu
                {compte.getIdentifiant(), "mauvais mot"},  // mot de passe faux
                {verrouille.getIdentifiant(), MDP},        // compte verrouillé, bon mot de passe
                {desactive.getIdentifiant(), MDP}}) {      // compte désactivé, bon mot de passe
            MvcResult resultat = connexion(essai[0], essai[1]).andExpect(status().isUnauthorized()).andReturn();
            corps.add(resultat.getResponse().getContentAsString());
            assertThat(resultat.getRequest().getSession(false)).isNull();
        }
        assertThat(corps).hasSize(4).containsOnly(corps.getFirst());
        assertThat(corps.getFirst()).contains("Identifiant ou mot de passe incorrect.");
    }

    @Test
    void cinquiemeEchec_verrouille15Minutes_puisDeverrouillageAutomatique() throws Exception {
        for (int i = 0; i < 4; i++) {
            connexion(compte.getIdentifiant(), "mauvais").andExpect(status().isUnauthorized());
        }
        connexion(compte.getIdentifiant(), MDP).andExpect(status().isOk()); // 4 échecs : pas encore verrouillé
        connexion(compte.getIdentifiant(), "mauvais").andExpect(status().isUnauthorized());

        connexion(compte.getIdentifiant(), MDP).andExpect(status().isUnauthorized());
        horloge.avancer(Duration.ofMinutes(14));
        connexion(compte.getIdentifiant(), MDP).andExpect(status().isUnauthorized());
        horloge.avancer(Duration.ofMinutes(1).plusSeconds(1));
        connexion(compte.getIdentifiant(), MDP).andExpect(status().isOk());

        String ressource = "compte " + compte.getIdentifiant();
        assertThat(compterAudit("ressource = ? AND action = 'LOGIN_ECHEC'", ressource)).isEqualTo(5);
        assertThat(compterAudit("ressource = ? AND action = 'COMPTE_VERROUILLE'", ressource)).isEqualTo(1);
        assertThat(compterAudit("ressource = ? AND action = 'LOGIN_REFUSE_COMPTE_VERROUILLE'", ressource)).isEqualTo(2);
    }

    @Test
    void essaisSimultanes_tousComptes() throws Exception {
        try (ExecutorService fils = Executors.newFixedThreadPool(5)) {
            List<Callable<Boolean>> essais = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                essais.add(() -> service.verifierMotDePasse(compte.getIdentifiant(), "mauvais").isPresent());
            }
            for (Future<Boolean> essai : fils.invokeAll(essais)) {
                assertThat(essai.get()).isFalse();
            }
        }
        assertThat(service.verifierMotDePasse(compte.getIdentifiant(), MDP)).isEmpty(); // 5 échecs : verrouillé
    }

    @Test
    void motDePasse_hacheEnBase() {
        String enBase = jdbc.queryForObject("SELECT mot_de_passe_hache FROM app.utilisateur WHERE id = ?", String.class,
                compte.getId());
        assertThat(enBase).startsWith("$argon2id$").doesNotContain(MDP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/moi", "/api/utilisateurs", "/api/audit", "/api/incidents"})
    void sessionPartielle_neDonneAucunDroit(String adresse) throws Exception {
        MockHttpSession partielle = sessionPartielle(compte.getIdentifiant(), MDP);
        mvc.perform(get(adresse).session(partielle)).andExpect(status().isUnauthorized());
    }

    @Test
    void sessionPartielle_neSertPasAUneAutreEtape_etExpireApres5Minutes() throws Exception {
        Utilisateur nouveau = creerCompte("ANALYSTE", NiveauClassification.INTERNE);
        jdbc.update("UPDATE app.utilisateur SET mot_de_passe_temporaire = true WHERE id = ?", nouveau.getId());

        // étape attendue : ENROLER_MFA, pas CHANGER_MOT_DE_PASSE
        changerMotDePasse(sessionPartielle(compte.getIdentifiant(), MDP), "un nouveau mot de passe")
                .andExpect(status().isUnauthorized());

        MockHttpSession partielle = sessionPartielle(nouveau.getIdentifiant(), MDP);
        horloge.avancer(Duration.ofMinutes(5));
        changerMotDePasse(partielle, "un nouveau mot de passe").andExpect(status().isUnauthorized());
    }

    @Test
    void changementDeMotDePasse_ancienEtFaibleRefuses_puisAccepte() throws Exception {
        jdbc.update("UPDATE app.utilisateur SET mot_de_passe_temporaire = true WHERE id = ?", compte.getId());
        MockHttpSession partielle = sessionPartielle(compte.getIdentifiant(), MDP);

        changerMotDePasse(partielle, MDP).andExpect(status().isBadRequest());
        changerMotDePasse(partielle, "court").andExpect(status().isBadRequest());
        changerMotDePasse(partielle, "motdepasse2026").andExpect(status().isBadRequest());
        changerMotDePasse(partielle, "un nouveau mot de passe").andExpect(status().isOk())
                .andExpect(jsonPath("$.etape").value("ENROLER_MFA"));

        connexion(compte.getIdentifiant(), MDP).andExpect(status().isUnauthorized());
        connexion(compte.getIdentifiant(), "un nouveau mot de passe").andExpect(status().isOk());
    }

    @Test
    void motDePasse_de128Emojis_choisiPuisAccepteALaConnexion() throws Exception {
        jdbc.update("UPDATE app.utilisateur SET mot_de_passe_temporaire = true WHERE id = ?", compte.getId());
        String emojis = "\uD83D\uDD12\uD83D\uDE80".repeat(64);
        changerMotDePasse(sessionPartielle(compte.getIdentifiant(), MDP), emojis).andExpect(status().isOk());
        connexion(compte.getIdentifiant(), emojis).andExpect(status().isOk());
    }

    @Test
    void compteDesactivePendantSaSession_401ALaRequeteSuivante() throws Exception {
        mvc.perform(get("/api/auth/moi").with(connecte(compte))).andExpect(status().isOk());
        jdbc.update("UPDATE app.utilisateur SET actif = false WHERE id = ?", compte.getId());
        mvc.perform(get("/api/auth/moi").with(connecte(compte))).andExpect(status().isUnauthorized());
    }

    @Test
    void moi_donneLeRoleLesPermissionsEtLHabilitation() throws Exception {
        mvc.perform(get("/api/auth/moi").with(connecte(compte)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identifiant").value(compte.getIdentifiant()))
                .andExpect(jsonPath("$.role").value("ANALYSTE"))
                .andExpect(jsonPath("$.habilitation").value("CONFIDENTIEL"))
                .andExpect(jsonPath("$.permissions.length()").value(9))
                .andExpect(jsonPath("$.motDePasseHache").doesNotExist());
    }

    @Test
    void deconnexion_fermeLaSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/auth/deconnexion").session(session).with(connecte(compte)))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        assertThat(compterAudit("acteur = ? AND action = 'DECONNEXION'", compte.getIdentifiant())).isEqualTo(1);
    }

    @Test
    void donneesAbsentesOuTropLongues_400() throws Exception {
        connexion("", MDP).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs.identifiant").exists());
        connexion("a".repeat(51), MDP).andExpect(status().isBadRequest());
        connexion("a", "x".repeat(257)).andExpect(status().isBadRequest());
        connexion("nul\\u0000", MDP).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/connexion").with(jetonCsrf()).contentType(MediaType.APPLICATION_JSON).content("{illisible"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La requête contient une donnée absente ou invalide."));
    }

    private ResultActions connexion(String identifiant, String motDePasse) throws Exception {
        return mvc.perform(post("/api/auth/connexion").with(jetonCsrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifiant\":\"%s\",\"motDePasse\":\"%s\"}".formatted(identifiant, motDePasse)));
    }

    private MockHttpSession sessionPartielle(String identifiant, String motDePasse) throws Exception {
        return (MockHttpSession) connexion(identifiant, motDePasse).andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions changerMotDePasse(MockHttpSession session, String nouveau) throws Exception {
        return mvc.perform(post("/api/auth/mot-de-passe").session(session).with(jetonCsrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"nouveauMotDePasse\":\"%s\"}".formatted(nouveau)));
    }
}
