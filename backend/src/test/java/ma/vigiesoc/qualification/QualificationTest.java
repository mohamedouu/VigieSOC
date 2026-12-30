package ma.vigiesoc.qualification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.TestIncidents;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.utilisateur.Utilisateur;

/** BF-09, BF-26, BF-27, RG-15 et RG-16 par l'API. La proposition de ces incidents est : FRAUD, MOYENNE, CONFIDENTIEL. */
class QualificationTest extends TestIncidents {

    private static final String VALIDATION = """
            {"categorie":"FRAUD","gravite":"MOYENNE","classification":"CONFIDENTIEL","techniques":["T1566"]}""";

    private Incident incident;

    @BeforeEach
    void declarer() throws Exception {
        String reponse = poster(declarant, "/api/incidents", DECLARATION.formatted("Titre", "Description"))
                .andReturn().getResponse().getContentAsString();
        incident = incidents.findById(UUID.fromString(JsonPath.read(reponse, "$.id"))).orElseThrow();
    }

    @Test
    void proposition_calculeeALaDeclaration_avecSesRegles() throws Exception {
        proposition(analyste).andExpect(status().isOk())
                .andExpect(jsonPath("$.categorie").value("FRAUD"))
                .andExpect(jsonPath("$.gravite").value("MOYENNE"))
                .andExpect(jsonPath("$.classification").value("CONFIDENTIEL"))
                .andExpect(jsonPath("$.technique.nom").value("Phishing"))
                .andExpect(jsonPath("$.regles[*].code").value(contains("G5", "C1")))
                .andExpect(jsonPath("$.regles[0].explication").isNotEmpty())
                .andExpect(jsonPath("$.techniquesPossibles.length()").value(7))
                .andExpect(jsonPath("$.statut").value("PROPOSEE"));
        proposition(declarant).andExpect(status().isForbidden());
        proposition(creerCompte("ANALYSTE", NiveauClassification.INTERNE)).andExpect(status().isNotFound());
    }

    @Test
    void recalcul_avecLaRecuperabilite_seulementAvantLaQualification() throws Exception {
        String corps = "{\"recuperabilite\":\"IMPOSSIBLE\"}";
        agir(creerCompte("ANALYSTE", NiveauClassification.INTERNE), incident, "proposition/recalcul", corps)
                .andExpect(status().isNotFound());
        agir(analyste, incident, "proposition/recalcul", corps).andExpect(status().isOk())
                .andExpect(jsonPath("$.gravite").value("CRITIQUE"))
                .andExpect(jsonPath("$.regles[0].code").value("G3"));
        agir(analyste, incident, "proposition/recalcul", "{}").andExpect(status().isBadRequest());

        agir(analyste, incident, "qualification", VALIDATION.replace("MOYENNE", "CRITIQUE"))
                .andExpect(status().isNoContent());
        agir(analyste, incident, "proposition/recalcul", corps).andExpect(status().isConflict());
    }

    @Test
    void rg15_validerSansChangement() throws Exception {
        agir(analyste, incident, "qualification", VALIDATION).andExpect(status().isNoContent());

        lire(analyste, incident.getId()).andExpect(jsonPath("$.statut").value("QUALIFIE"))
                .andExpect(jsonPath("$.analyse.gravite").value("MOYENNE"))
                .andExpect(jsonPath("$.analyse.techniques[0].identifiant").value("T1566"))
                .andExpect(jsonPath("$.chronologie[1].description")
                        .value("a qualifié l'incident : gravité Moyenne, classification Confidentiel"));
        proposition(analyste).andExpect(jsonPath("$.statut").value("VALIDEE"))
                .andExpect(jsonPath("$.validePar.id").value(analyste.getId().toString()));
        assertThat(compterAudit("ressource = ? AND action = 'QUALIFICATION_VALIDEE'", incident.getReference()))
                .isEqualTo(1);
        agir(analyste, incident, "qualification", VALIDATION).andExpect(status().isConflict()); // une seule fois
    }

    @Test
    void rg15_correction_justifieeEtJournalisee() throws Exception {
        String correction = VALIDATION.replace("MOYENNE", "ELEVEE");
        agir(analyste, incident, "qualification", correction).andExpect(status().isBadRequest());
        agir(analyste, incident, "qualification", correction.replace("}", ",\"justification\":\"  \"}"))
                .andExpect(status().isBadRequest());
        assertThat(recharger(incident).getStatut()).isEqualTo(StatutIncident.NOUVEAU);

        agir(analyste, incident, "qualification", correction.replace("}", ",\"justification\":\"dossiers de paie\"}"))
                .andExpect(status().isNoContent());
        proposition(analyste).andExpect(jsonPath("$.statut").value("CORRIGEE"))
                .andExpect(jsonPath("$.gravite").value("MOYENNE")) // la proposition d'origine reste visible
                .andExpect(jsonPath("$.justificationCorrection").value("dossiers de paie"));
        lire(analyste, incident.getId()).andExpect(jsonPath("$.chronologie[1].description").value(
                "a qualifié l'incident : gravité Élevée (proposition : Moyenne), classification Confidentiel"));
        assertThat(jdbc.queryForObject("SELECT details FROM audit.evenement WHERE ressource = ? "
                + "AND action = 'QUALIFICATION_CORRIGEE'", String.class, incident.getReference()))
                .isEqualTo("proposé : FRAUD, MOYENNE, CONFIDENTIEL, T1566 -> "
                        + "validé : FRAUD, ELEVEE, CONFIDENTIEL, T1566");
    }

    @Test
    void techniques_ajouterNEstPasUneCorrection_retirerEnEstUne() throws Exception {
        agir(analyste, incident, "qualification", VALIDATION.replace("[\"T1566\"]", "[\"T1078\"]"))
                .andExpect(status().isBadRequest());
        agir(analyste, incident, "qualification", VALIDATION.replace("[\"T1566\"]", "[\"T1566\",\"T9999\"]"))
                .andExpect(status().isBadRequest());
        agir(analyste, incident, "qualification", VALIDATION.replace("[\"T1566\"]", "[\"T1566\",\"T1078\"]"))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.incident_technique WHERE incident_id = ?", Long.class,
                incident.getId())).isEqualTo(2);
    }

    @Test
    void rg16_secret_seulementParLeResponsable() throws Exception {
        String secret = VALIDATION.replace("CONFIDENTIEL", "SECRET").replace("}", ",\"justification\":\"sensible\"}");
        agir(creerCompte("ANALYSTE", NiveauClassification.SECRET), incident, "qualification", secret)
                .andExpect(status().isForbidden());
        assertThat(recharger(incident).getStatut()).isEqualTo(StatutIncident.NOUVEAU);
        agir(responsable, incident, "qualification", secret).andExpect(status().isNoContent());
        assertThat(recharger(incident).getClassification()).isEqualTo(NiveauClassification.SECRET);
    }

    @Test
    void categorieTest_choisieParLeSoc() throws Exception {
        agir(analyste, incident, "qualification", VALIDATION.replace("FRAUD", "TEST").replace("MOYENNE", "INFO")
                .replace("}", ",\"justification\":\"exercice annuel\"}")).andExpect(status().isNoContent());
        lire(analyste, incident.getId()).andExpect(jsonPath("$.analyse.categorie").value("TEST"));
    }

    @Test
    void techniqueAvecUnCaractereNul_400() throws Exception {
        agir(analyste, incident, "qualification", VALIDATION.replace("T1566", "T\\u0000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erreurs").isNotEmpty());
    }

    @Test
    void rg06_unAnalysteTropPeuHabilite_neQualifiePas() throws Exception {
        agir(creerCompte("ANALYSTE", NiveauClassification.INTERNE), incident, "qualification", VALIDATION)
                .andExpect(status().isNotFound());
        agir(creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL), incident, "qualification", VALIDATION)
                .andExpect(status().isNoContent());
    }

    /** Vie complète par l'API : Nouveau, Qualifié, Assigné, En cours, Résolu, Clôturé. */
    @Test
    void vieComplete_deNouveauAClos() throws Exception {
        agir(analyste, incident, "qualification", VALIDATION).andExpect(status().isNoContent());
        agir(responsable, incident, "affectation", "{\"analysteId\":\"" + analyste.getId() + "\"}")
                .andExpect(status().isNoContent());
        agir(analyste, incident, "demarrage", "").andExpect(status().isNoContent());
        agir(analyste, incident, "resolution", "{\"compteRendu\":\"Fait\"}").andExpect(status().isNoContent());
        agir(responsable, incident, "cloture", "").andExpect(status().isNoContent());
        lire(declarant, incident.getId()).andExpect(jsonPath("$.statut").value("CLOTURE"))
                .andExpect(jsonPath("$.chronologie[*].type")
                        .value(contains("DECLARATION", "DEMARRAGE", "RESOLUTION", "CLOTURE")));
    }

    private ResultActions proposition(Utilisateur u) throws Exception {
        return mvc.perform(get("/api/incidents/" + incident.getId() + "/proposition").with(connecte(u)));
    }
}
