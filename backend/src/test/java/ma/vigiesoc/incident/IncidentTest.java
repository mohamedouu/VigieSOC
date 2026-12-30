package ma.vigiesoc.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.TestIncidents;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/** BF-06 à BF-16 par l'API. */
class IncidentTest extends TestIncidents {

    @Test
    void declarer_confidentielParDefaut_chiffreEnBase_etTrace() throws Exception {
        String reponse = poster(declarant, "/api/incidents", DECLARATION.formatted("Courriel suspect", "J'ai cliqué"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value(matchesPattern("INC-20\\d\\d-\\d{4,}")))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(reponse, "$.id"));

        lire(analyste, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Courriel suspect"))
                .andExpect(jsonPath("$.description").value("J'ai cliqué"))
                .andExpect(jsonPath("$.natureDeclaree").value("FRAUD"))
                .andExpect(jsonPath("$.statut").value("NOUVEAU"))
                .andExpect(jsonPath("$.declarant.id").value(declarant.getId().toString()))
                .andExpect(jsonPath("$.analyse.classification").value("CONFIDENTIEL"))
                .andExpect(jsonPath("$.analyse.gravite").value((Object) null))
                .andExpect(jsonPath("$.analyse.categorie").value((Object) null))
                .andExpect(jsonPath("$.chronologie[0].description").value("a déclaré l'incident"));
        assertThat(jdbc.queryForObject("SELECT description || elements_techniques FROM app.incident WHERE id = ?",
                String.class, id)).doesNotContain("cliqué").doesNotContain("PC-12");
        assertThat(compterAudit("acteur = ? AND action = 'INCIDENT_DECLARE' AND ressource = ?",
                declarant.getIdentifiant(), JsonPath.<String>read(reponse, "$.reference"))).isEqualTo(1);
    }

    @Test
    void scriptDansLaDescription_garde_telQuel_enJson() throws Exception {
        String charge = "<script>alert('xss')</script><img src=x onerror=alert(1)>";
        String reponse = poster(declarant, "/api/incidents", DECLARATION.formatted(charge, charge))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        ResultActions lecture = lire(declarant, JsonPath.read(reponse, "$.id"))
                .andExpect(jsonPath("$.description").value(charge)).andExpect(jsonPath("$.titre").value(charge));
        assertThat(lecture.andReturn().getResponse().getContentType()).isEqualTo("application/json");
    }

    @Test
    void declarer_donneesInvalides_400() throws Exception {
        refuserDeclaration(DECLARATION.formatted("x".repeat(151), "ok"), "titre");
        refuserDeclaration(DECLARATION.formatted("ok", "x".repeat(5001)), "description");
        refuserDeclaration(DECLARATION.formatted(" ", "ok"), "titre");
        refuserDeclaration(DECLARATION.formatted("deux\\nlignes", "ok"), "titre");
        refuserDeclaration(DECLARATION.formatted("nul\\u0000", "ok"), "titre");
        refuserDeclaration(DECLARATION.formatted("ok", "ok").replace("\"PC-12\"", "\"" + "x".repeat(5001) + "\""),
                "elementsTechniques");
        refuserDeclaration(DECLARATION.formatted("ok", "ok").replace("\"impactFonctionnel\":\"FAIBLE\",", ""),
                "impactFonctionnel");
        refuserDeclaration(DECLARATION.formatted("ok", "ok").replace("FRAUD", "INCONNUE"), null);
        refuserDeclaration(DECLARATION.formatted("ok", "ok").replace("FRAUD", "TEST"), null); // réservé au SOC
        poster(declarant, "/api/incidents", DECLARATION.formatted("x".repeat(150), "x".repeat(5000)))
                .andExpect(status().isCreated());
        poster(declarant, "/api/incidents", DECLARATION.formatted("ok", "ok")
                .replace("\"fichiersChiffres\":false,", "").replace("\"elementsTechniques\":\"PC-12\",", ""))
                .andExpect(status().isCreated()); // champs facultatifs
    }

    private void refuserDeclaration(String corps, String champ) throws Exception {
        ResultActions resultat = poster(declarant, "/api/incidents", corps).andExpect(status().isBadRequest());
        if (champ != null) {
            resultat.andExpect(jsonPath("$.erreurs." + champ).exists());
        }
    }

    @Test
    void affectation_puisReassignation_puisTraitementJusquALaCloture() throws Exception {
        Utilisateur second = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
        Incident incident = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.INTERNE);

        affecter(incident, analyste).andExpect(status().isNoContent());
        affecter(incident, second).andExpect(status().isNoContent());
        agir(second, incident, "demarrage", "").andExpect(status().isNoContent());
        agir(second, incident, "indicateurs", "{\"type\":\"Adresse IP\",\"valeur\":\"203.0.113.42\"}")
                .andExpect(status().isCreated());
        agir(second, incident, "commentaires", "{\"contenu\":\"Poste isolé\"}").andExpect(status().isCreated());
        agir(second, incident, "escalade", "").andExpect(status().isNoContent());
        agir(second, incident, "resolution", "{\"compteRendu\":\"Mot de passe changé\"}")
                .andExpect(status().isNoContent());
        agir(responsable, incident, "cloture", "").andExpect(status().isNoContent());

        lire(responsable, incident.getId())
                .andExpect(jsonPath("$.statut").value("CLOTURE"))
                .andExpect(jsonPath("$.dateCloture").exists())
                .andExpect(jsonPath("$.analyse.analyste.id").value(second.getId().toString()))
                .andExpect(jsonPath("$.analyse.resoluPar.id").value(second.getId().toString()))
                .andExpect(jsonPath("$.analyse.cloturePar.id").value(responsable.getId().toString()))
                .andExpect(jsonPath("$.analyse.compteRendu").value("Mot de passe changé"))
                .andExpect(jsonPath("$.analyse.escaladeLe").exists())
                .andExpect(jsonPath("$.analyse.indicateurs[0].valeur").value("203.0.113.42"))
                .andExpect(jsonPath("$.commentaires[0].contenu").value("Poste isolé"))
                .andExpect(jsonPath("$.chronologie[*].type").value(contains("AFFECTATION", "REAFFECTATION", "DEMARRAGE",
                        "INDICATEUR", "COMMENTAIRE", "ESCALADE", "RESOLUTION", "CLOTURE")));
        assertThat(jdbc.queryForList("SELECT action FROM audit.evenement WHERE ressource = ? ORDER BY numero",
                String.class, incident.getReference())).containsExactly("INCIDENT_ASSIGNE", "INCIDENT_REASSIGNE",
                        "INCIDENT_DEMARRE", "INDICATEUR_AJOUTE", "COMMENTAIRE_AJOUTE", "INCIDENT_ESCALADE",
                        "INCIDENT_RESOLU", "INCIDENT_CLOTURE");
    }

    @Test
    void rejeter_avecMotif() throws Exception {
        Incident incident = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.INTERNE);
        agir(responsable, incident, "rejet", "{\"motif\":\"\"}").andExpect(status().isBadRequest());
        agir(responsable, incident, "rejet", "{\"motif\":\"Faux positif\"}").andExpect(status().isNoContent());
        lire(responsable, incident.getId()).andExpect(jsonPath("$.statut").value("REJETE"))
                .andExpect(jsonPath("$.analyse.motifRejet").value("Faux positif"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "EN_COURS | analyste    | demarrage    | {}",
            "ASSIGNE  | analyste    | resolution   | {\"compteRendu\":\"x\"}",
            "ASSIGNE  | analyste    | escalade     | {}",
            "ASSIGNE  | responsable | rejet        | {\"motif\":\"x\"}",
            "EN_COURS | responsable | cloture      | {}",
            "CLOTURE  | declarant   | commentaires | {\"contenu\":\"x\"}",
            "REJETE   | responsable | commentaires | {\"contenu\":\"x\"}",
            "CLOTURE  | responsable | reclassement | {\"classification\":\"PUBLIC\"}",
            "RESOLU   | analyste    | indicateurs  | {\"type\":\"x\",\"valeur\":\"x\"}"})
    void mauvaisStatut_409_etRienNeChange(StatutIncident statut, String acteur, String action, String corps)
            throws Exception {
        Incident incident = creerIncident(statut, NiveauClassification.INTERNE);
        Utilisateur u = switch (acteur) {
            case "analyste" -> analyste;
            case "responsable" -> responsable;
            default -> declarant;
        };
        if (statut == StatutIncident.RESOLU) { // un indicateur reste possible tant que l'incident n'est pas terminé
            agir(u, incident, action, corps).andExpect(status().isCreated());
            return;
        }
        agir(u, incident, action, corps).andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Action impossible"));
        assertThat(recharger(incident).getStatut()).isEqualTo(statut);
    }

    @Test
    void deuxModificationsEnMemeTemps_uneSeuleReussit() throws Exception {
        Incident incident = creerIncident(StatutIncident.ASSIGNE, NiveauClassification.INTERNE);
        Callable<Integer> demarrage = () -> agir(analyste, incident, "demarrage", "").andReturn().getResponse()
                .getStatus();
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> resultats = fils.invokeAll(List.of(demarrage, demarrage));
            assertThat(List.of(resultats.get(0).get(), resultats.get(1).get())).containsExactlyInAnyOrder(204, 409);
        }
        assertThat(compterAudit("ressource = ? AND action = 'INCIDENT_DEMARRE'", incident.getReference())).isEqualTo(1);
    }

    @Test
    void versionPerimee_refusee() {
        Incident incident = creerIncident(StatutIncident.ASSIGNE, NiveauClassification.INTERNE);
        Incident premiere = recharger(incident);
        Incident seconde = recharger(incident);
        premiere.demarrer(horloge.instant().plusSeconds(1));
        incidents.save(premiere);
        seconde.demarrer(horloge.instant().plusSeconds(2));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> incidents.save(seconde))
                .isInstanceOf(org.springframework.dao.OptimisticLockingFailureException.class);
    }

    @Test
    void analystesPossibles_assezHabilites_avecLeurCharge() throws Exception {
        Utilisateur secret = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.INTERNE, Gravite.FAIBLE, secret);
        creerIncident(declarant, StatutIncident.RESOLU, NiveauClassification.INTERNE, Gravite.FAIBLE, secret);
        Incident incident = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.SECRET);

        String reponse = mvc.perform(get("/api/incidents/" + incident.getId() + "/analystes-possibles")
                .with(connecte(responsable))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(reponse, "$[*].id")).contains(secret.getId().toString())
                .doesNotContain(analyste.getId().toString(), responsable.getId().toString());
        assertThat(JsonPath.<List<String>>read(reponse, "$[*].habilitation")).containsOnly("SECRET");
        assertThat(JsonPath.<List<Integer>>read(reponse,
                "$[?(@.id=='" + secret.getId() + "')].incidentsOuverts")).containsExactly(1);
    }

    @Test
    void liste_filtres_recherche_tri_etPages() throws Exception {
        Incident faible = creerIncident(declarant, StatutIncident.QUALIFIE, NiveauClassification.INTERNE,
                Gravite.FAIBLE, null);
        Incident critique = creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL,
                Gravite.CRITIQUE, analyste);
        Incident nouveau = creerIncident(StatutIncident.NOUVEAU, null);

        // « declareParMoi » limite la liste aux trois incidents de ce test
        verifierListe("tri=GRAVITE", critique, faible, nouveau);
        verifierListe("tri=GRAVITE&croissant=true", nouveau, faible, critique);
        verifierListe("tri=DATE_DECLARATION&croissant=true", faible, critique, nouveau);
        verifierListe("", nouveau, critique, faible); // dernière activité d'abord
        verifierListe("statut=NOUVEAU", nouveau);
        verifierListe("recherche=" + critique.getReference().toUpperCase(), critique);
        verifierListe("recherche=titre", nouveau, critique, faible);
        verifierListe("recherche=%"); // « % » est un caractère comme un autre
        verifierListe("recherche=_");

        mvc.perform(get("/api/incidents?gravite=CRITIQUE&classification=CONFIDENTIEL&categorie=FRAUD&assigneAMoi=true")
                .with(connecte(analyste))).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].analyse.gravite").value("CRITIQUE"))
                .andExpect(jsonPath("$.contenu[0].analyse.analyste.id").value(analyste.getId().toString()));
        mvc.perform(get("/api/incidents?nonAssigne=true&recherche=" + faible.getReference()).with(connecte(analyste)))
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/incidents?nonAssigne=true&recherche=" + critique.getReference()).with(connecte(analyste)))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/incidents?taille=2&page=1").with(connecte(declarant)))
                .andExpect(jsonPath("$.total").value(3)).andExpect(jsonPath("$.contenu.length()").value(1));
    }

    private void verifierListe(String criteres, Incident... attendus) throws Exception {
        Utilisateur moi = creerCompteHabilite();
        String reponse = mvc.perform(get("/api/incidents?declareParMoi=true&" + criteres).with(connecte(moi)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(reponse, "$.contenu[*].reference"))
                .containsExactly(java.util.Arrays.stream(attendus).map(Incident::getReference).toArray(String[]::new));
    }

    /** Le déclarant avec une habilitation suffisante : il voit la gravité de ses incidents. */
    private Utilisateur creerCompteHabilite() {
        jdbc.update("UPDATE app.utilisateur SET habilitation = 'SECRET' WHERE id = ?", declarant.getId());
        return declarant;
    }

    @Test
    void liste_parametresInvalides_400_sansDetailTechnique() throws Exception {
        for (String critere : List.of("statut=INCONNU", "tri=motDePasse", "taille=101", "taille=0", "page=-1",
                "recherche=" + "x".repeat(101), "recherche=a\u0000")) {
            String corps = mvc.perform(get("/api/incidents?" + critere).with(connecte(analyste)))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertThat(corps).doesNotContain("java", "ma.vigiesoc");
        }
        mvc.perform(get("/api/incidents/pas-un-uuid").with(connecte(analyste))).andExpect(status().isBadRequest());
    }

    private ResultActions affecter(Incident incident, Utilisateur a) throws Exception {
        return agir(responsable, incident, "affectation", "{\"analysteId\":\"" + a.getId() + "\"}");
    }
}
