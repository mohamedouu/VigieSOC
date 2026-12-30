package ma.vigiesoc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** Profils « dev » (contrat d'API) et « demo » (données de démonstration), sur une base neuve. */
@SpringBootTest(properties = {"logging.level.root=warn", "spring.main.banner-mode=off"})
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "demo"})
class ProfilsDevEtDemoTest {

    private static final String MDP_DEMO = TestIntegration.secretAleatoire();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private UtilisateurRepository utilisateurs;

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry registre) {
        TestIntegration.configurer(registre, TestIntegration.demarrerUneBase());
        registre.add("VIGIESOC_DEMO_MOT_DE_PASSE", () -> MDP_DEMO);
    }

    @Test
    void comptesEtIncidentsDesMaquettes() throws Exception {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.utilisateur", Long.class)).isEqualTo(11);
        lire("k.alaoui", "/api/incidents?taille=100").andExpect(jsonPath("$.total").value(15));
        lire("k.alaoui", "/api/incidents?tri=REFERENCE&taille=1")
                .andExpect(jsonPath("$.contenu[0].reference").value(startsWith("INC-")))
                .andExpect(jsonPath("$.contenu[0].titre").value(startsWith("Courriel d'hameçonnage")));
        lire("f.elidrissi", "/api/incidents").andExpect(jsonPath("$.total").value(3));
        // Habilitation Interne : des deux incidents assignés, il voit seulement celui qu'il a déclaré, en vue limitée
        lire("o.elfassi", "/api/incidents?statut=ASSIGNE").andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].analyse").doesNotExist());
        lire("k.alaoui", "/api/tableau-de-bord").andExpect(jsonPath("$.incidents.ouverts").value(12))
                .andExpect(jsonPath("$.incidents.aAssigner").value(1))
                .andExpect(jsonPath("$.incidents.aCloturer").value(2))
                .andExpect(jsonPath("$.incidents.ouvertsParGravite.CRITIQUE").value(2));
        lire("h.ouazzani", "/api/tableau-de-bord").andExpect(jsonPath("$.comptes.DESACTIVE").value(1));
    }

    @Test
    void connexion_avecLeMotDePasseCommun_puisEnrolementMfa() throws Exception {
        mvc.perform(post("/api/auth/connexion").with(TestIntegration.jetonCsrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifiant\":\"y.benali\",\"motDePasse\":\"" + MDP_DEMO + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.etape").value("ENROLER_MFA"));
    }

    @Test
    void journalDAudit_intactEtDansLOrdreDuTemps() throws Exception {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM (SELECT horodatage < lag(horodatage) OVER (ORDER BY numero) "
                + "AS recule FROM audit.evenement) t WHERE recule", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT max(horodatage) FROM audit.evenement", Timestamp.class)
                .toInstant()).isBefore(Instant.now().plusSeconds(1));
        mvc.perform(post("/api/audit/verification").with(connecte("l.chraibi")))
                .andExpect(jsonPath("$.intact").value(true));
    }

    /**
     * Le contrat publié est toujours à jour. Après un changement voulu de l'API, il se réécrit avec :
     * ./mvnw test -Dtest=ProfilsDevEtDemoTest -Dcontrat.ecrire=true
     */
    @Test
    void contratDApi_identiqueAuFichierPublie() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        String contrat = lire("y.benali", "/v3/api-docs").andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n") + "\n";
        Path fichier = Path.of("../docs/api/openapi.json");
        if (Boolean.getBoolean("contrat.ecrire")) {
            Files.createDirectories(fichier.getParent());
            Files.writeString(fichier, contrat);
        }
        assertThat(contrat).isEqualTo(Files.readString(fichier).replace("\r\n", "\n"));
    }

    private ResultActions lire(String identifiant, String adresse) throws Exception {
        return mvc.perform(get(adresse).with(connecte(identifiant))).andExpect(status().isOk());
    }

    private RequestPostProcessor connecte(String identifiant) {
        return TestIntegration.connecte(utilisateurs.findByIdentifiant(identifiant).orElseThrow());
    }
}
