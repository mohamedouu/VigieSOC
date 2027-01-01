package ma.vigiesoc.demande;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.TestIncidents;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.utilisateur.Utilisateur;

/** BF-23 à BF-25, BF-27, RG-10 à RG-14, RG-18 et ES-20. */
class DemandeTest extends TestIncidents {

    @Test
    void rg14_accepter_appliqueLaNouvelleValeur_etGardeLAncienne() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "DESCRIPTION", "Le PC redémarre seul").andExpect(status().isCreated());
        assertThat(recharger(incident).getDescription()).isEqualTo("Description"); // RG-10 : rien avant la décision

        accepter(analyste, incident).andExpect(status().isNoContent());

        assertThat(recharger(incident).getDescription()).isEqualTo("Le PC redémarre seul");
        lire(analyste, incident.getId())
                .andExpect(jsonPath("$.chronologie[1].type").value("DEMANDE_ACCEPTEE"))
                .andExpect(jsonPath("$.chronologie[1].valeurAvant").value("Description"))
                .andExpect(jsonPath("$.chronologie[1].valeurApres").value("Le PC redémarre seul"));
        historique(declarant, incident).andExpect(jsonPath("$[0].statut").value("ACCEPTEE"))
                .andExpect(jsonPath("$[0].ancienneValeur").value("Description"))
                .andExpect(jsonPath("$[0].decideur").doesNotExist()); // vue limitée
        historique(analyste, incident).andExpect(jsonPath("$[0].decideur.id").value(analyste.getId().toString()));
        assertThat(jdbc.queryForList("SELECT action || ' ' || details FROM audit.evenement WHERE ressource = ? "
                + "ORDER BY numero", String.class, incident.getReference()))
                .containsExactly("MODIFICATION_DEMANDEE DESCRIPTION", "MODIFICATION_ACCEPTEE DESCRIPTION");
        accepter(analyste, incident).andExpect(status().isConflict()); // déjà décidée
    }

    @Test
    void rg14_refuser_motifObligatoire_etVisibleParLeDeclarant() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "Autre titre").andExpect(status().isCreated());

        refuser(analyste, incident, " ").andExpect(status().isBadRequest());
        refuser(analyste, incident, "Titre déjà clair").andExpect(status().isNoContent());

        assertThat(recharger(incident).getTitre()).isEqualTo(incident.getTitre());
        historique(declarant, incident).andExpect(jsonPath("$[0].statut").value("REFUSEE"))
                .andExpect(jsonPath("$[0].motifRefus").value("Titre déjà clair"));
        demander(declarant, incident, "TITRE", "Encore un autre").andExpect(status().isCreated()); // de nouveau possible
    }

    @Test
    void rg11_seulementSurSonPropreIncident() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(creerCompte("DECLARANT", NiveauClassification.SECRET), incident, "TITRE", "x")
                .andExpect(status().isNotFound());
        demander(analyste, incident, "TITRE", "x").andExpect(status().isForbidden()); // il le lit, mais n'est pas déclarant
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
    }

    @ParameterizedTest
    @CsvSource({"GRAVITE, CRITIQUE", "CLASSIFICATION, PUBLIC", "STATUT, CLOTURE", "NATURE_DECLAREE, INCONNUE",
            "NATURE_DECLAREE, TEST", "IMPACT_FONCTIONNEL, 3", "IMPACT_INFORMATION, aucune", "TITRE, Titre identique"})
    void rg11_champNonModifiable_ouValeurInvalide_400(String champ, String valeur) throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, champ, valeur.equals("Titre identique") ? incident.getTitre() : valeur)
                .andExpect(status().isBadRequest());
    }

    @Test
    void valeursTropLongues_400() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x".repeat(151)).andExpect(status().isBadRequest());
        demander(declarant, incident, "DESCRIPTION", "x".repeat(5001)).andExpect(status().isBadRequest());
        demander(declarant, incident, "TITRE", "x".repeat(150)).andExpect(status().isCreated());
    }

    @Test
    void rg13_uneSeuleDemandeEnAttente() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "Un").andExpect(status().isCreated());
        demander(declarant, incident, "DESCRIPTION", "Deux").andExpect(status().isConflict());
    }

    @Test
    void rg13_deuxDemandesEnMemeTemps_uneSeuleReussit() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            List<Future<Integer>> resultats = fils.invokeAll(List.of(
                    () -> demander(declarant, incident, "TITRE", "Un").andReturn().getResponse().getStatus(),
                    () -> demander(declarant, incident, "TITRE", "Deux").andReturn().getResponse().getStatus()));
            assertThat(List.of(resultats.get(0).get(), resultats.get(1).get())).containsExactlyInAnyOrder(201, 409);
        }
    }

    @ParameterizedTest
    @EnumSource(value = StatutIncident.class, names = {"CLOTURE", "REJETE"})
    void rg13_aucuneDemandeSurUnIncidentTermine(StatutIncident statut) throws Exception {
        demander(declarant, creerIncident(statut, NiveauClassification.CONFIDENTIEL), "TITRE", "x")
                .andExpect(status().isConflict());
    }

    @Test
    void rg18_niClotureNiRejet_tantQuUneDemandeEstEnAttente() throws Exception {
        Incident resolu = creerIncident(StatutIncident.RESOLU, NiveauClassification.CONFIDENTIEL);
        demander(declarant, resolu, "TITRE", "x").andExpect(status().isCreated());
        agir(responsable, resolu, "cloture", "").andExpect(status().isConflict());
        assertThat(recharger(resolu).getStatut()).isEqualTo(StatutIncident.RESOLU);
        refuser(analyste, resolu, "non").andExpect(status().isNoContent());
        agir(responsable, resolu, "cloture", "").andExpect(status().isNoContent());

        Incident qualifie = creerIncident(declarant, StatutIncident.QUALIFIE, NiveauClassification.CONFIDENTIEL,
                Gravite.FAIBLE, null);
        demander(declarant, qualifie, "TITRE", "x").andExpect(status().isCreated());
        agir(responsable, qualifie, "rejet", "{\"motif\":\"x\"}").andExpect(status().isConflict());
        accepter(responsable, qualifie).andExpect(status().isNoContent());
        agir(responsable, qualifie, "rejet", "{\"motif\":\"x\"}").andExpect(status().isNoContent());
    }

    // --- RG-12 : qui décide ? ---

    @Test
    void rg12_analysteAssigne_etPersonneDAutre() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
        accepter(creerCompte("ANALYSTE", NiveauClassification.SECRET), incident).andExpect(status().isForbidden());
        accepter(responsable, incident).andExpect(status().isForbidden());
        accepter(declarant, incident).andExpect(status().isForbidden()); // pas la permission
        accepter(analyste, incident).andExpect(status().isNoContent());
    }

    @Test
    void rg12_sansAnalyste_leResponsableDecide() throws Exception {
        Incident incident = creerIncident(declarant, StatutIncident.QUALIFIE, NiveauClassification.CONFIDENTIEL,
                Gravite.FAIBLE, null);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
        accepter(analyste, incident).andExpect(status().isForbidden());
        accepter(responsable, incident).andExpect(status().isNoContent());
    }

    @Test
    void rg12_leDemandeurNeDecideJamais() throws Exception {
        // L'analyste assigné est aussi le déclarant : un Responsable décide
        Incident incident = creerIncident(analyste, StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL,
                Gravite.FAIBLE, analyste);
        demander(analyste, incident, "TITRE", "x").andExpect(status().isCreated());
        accepter(analyste, incident).andExpect(status().isForbidden());
        refuser(analyste, incident, "x").andExpect(status().isForbidden());
        accepter(responsable, incident).andExpect(status().isNoContent());

        // Un Responsable ne décide pas de sa propre demande : un autre Responsable le fait
        Incident sien = creerIncident(responsable, StatutIncident.QUALIFIE, NiveauClassification.CONFIDENTIEL,
                Gravite.FAIBLE, null);
        demander(responsable, sien, "TITRE", "x").andExpect(status().isCreated());
        accepter(responsable, sien).andExpect(status().isForbidden());
        accepter(creerCompte("RESPONSABLE", NiveauClassification.SECRET), sien).andExpect(status().isNoContent());
    }

    // --- RG-12 étendue : l'analyste assigné ne peut plus répondre, un Responsable décide ---

    @Test
    void rg12_analysteDesactive_leResponsableDecide() throws Exception {
        Incident incident = creerIncident(StatutIncident.RESOLU, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
        modifierCompte(analyste, "{\"actif\":false}");

        accepter(analyste, incident).andExpect(status().isUnauthorized()); // sa session est fermée
        accepter(responsable, incident).andExpect(status().isNoContent());
    }

    @Test
    void rg12_analysteRetrograde_leResponsableDecide() throws Exception {
        Incident incident = creerIncident(StatutIncident.RESOLU, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
        modifierCompte(analyste, "{\"role\":\"DECLARANT\"}"); // possible : l'incident n'est plus en traitement (RG-19)

        accepter(analyste, incident).andExpect(status().isForbidden()); // plus la permission
        accepter(responsable, incident).andExpect(status().isNoContent());
    }

    @Test
    void rg12_habilitationAbaissee_leResponsableDecide() throws Exception {
        Incident incident = creerIncident(StatutIncident.RESOLU, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
        modifierCompte(analyste, "{\"habilitation\":\"INTERNE\"}");

        accepter(analyste, incident).andExpect(status().isNotFound()); // il ne lit plus l'incident
        accepter(responsable, incident).andExpect(status().isNoContent());
    }

    @Test
    void rg12_analysteApte_leResponsableNeDecidePas() throws Exception {
        Incident incident = creerIncident(StatutIncident.RESOLU, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());

        accepter(responsable, incident).andExpect(status().isForbidden());
        assertThat(compterAudit("acteur = ? AND resultat = 'REFUS' AND details = 'règle A3 (RG-12)'",
                responsable.getIdentifiant())).isEqualTo(1);
        accepter(analyste, incident).andExpect(status().isNoContent());
    }

    private void modifierCompte(Utilisateur cible, String corps) throws Exception {
        mvc.perform(patch("/api/utilisateurs/" + cible.getId()).with(connecte(creerCompte("ADMINISTRATEUR", null)))
                .contentType(MediaType.APPLICATION_JSON).content(corps)).andExpect(status().isOk());
    }

    @Test
    void demandeDUnAutreIncident_404() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        Incident autre = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "TITRE", "x").andExpect(status().isCreated());
        agir(analyste, autre, "demandes/" + derniereDemande(incident) + "/acceptation", "")
                .andExpect(status().isNotFound());
        accepter(creerCompte("ANALYSTE", NiveauClassification.INTERNE), incident).andExpect(status().isNotFound());
        historique(creerCompte("DECLARANT", NiveauClassification.SECRET), incident).andExpect(status().isNotFound());
    }

    // --- BF-27 : effet sur la proposition ---

    @Test
    void bf27_reponseDImpactCorrigee_avantLaQualification_recalculeLaProposition() throws Exception {
        String reponse = poster(declarant, "/api/incidents", DECLARATION.formatted("t", "d")).andReturn()
                .getResponse().getContentAsString();
        Incident incident = incidents.findById(UUID.fromString(JsonPath.read(reponse, "$.id"))).orElseThrow();
        demander(declarant, incident, "IMPACT_FONCTIONNEL", "CRITIQUE").andExpect(status().isCreated());
        accepter(responsable, incident).andExpect(status().isNoContent());

        mvc.perform(get("/api/incidents/" + incident.getId() + "/proposition").with(connecte(analyste)))
                .andExpect(jsonPath("$.gravite").value("CRITIQUE"));
        lire(analyste, incident.getId()).andExpect(jsonPath("$.chronologie[*].type")
                .value(hasItem("PROPOSITION_RECALCULEE")));
        assertThat(compterAudit("ressource = ? AND details = 'IMPACT_FONCTIONNEL : FAIBLE -> CRITIQUE'",
                incident.getReference())).isEqualTo(2); // demande puis acceptation (ES-20)
    }

    @Test
    void bf27_reponseDImpactCorrigee_apresLaQualification_neChangeRien_maisSignale() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        demander(declarant, incident, "IMPACT_INFORMATION", "DESTRUCTION").andExpect(status().isCreated());
        accepter(analyste, incident).andExpect(status().isNoContent());

        assertThat(recharger(incident).getGravite()).isEqualTo(Gravite.MOYENNE);
        lire(analyste, incident.getId()).andExpect(jsonPath("$.impactInformation").value("DESTRUCTION"))
                .andExpect(jsonPath("$.chronologie[*].type").value(hasItem("A_REEVALUER")));
        lire(declarant, incident.getId()).andExpect(jsonPath("$.chronologie[*].type")
                .value(not(hasItem("A_REEVALUER"))));
    }

    private ResultActions demander(Utilisateur u, Incident incident, String champ, String valeur) throws Exception {
        return agir(u, incident, "demandes", "{\"champ\":\"%s\",\"nouvelleValeur\":\"%s\",\"justification\":\"oubli\"}"
                .formatted(champ, valeur));
    }

    private ResultActions accepter(Utilisateur u, Incident incident) throws Exception {
        return agir(u, incident, "demandes/" + derniereDemande(incident) + "/acceptation", "");
    }

    private ResultActions refuser(Utilisateur u, Incident incident, String motif) throws Exception {
        return agir(u, incident, "demandes/" + derniereDemande(incident) + "/refus", "{\"motif\":\"" + motif + "\"}");
    }

    private ResultActions historique(Utilisateur u, Incident incident) throws Exception {
        return mvc.perform(get("/api/incidents/" + incident.getId() + "/demandes").with(connecte(u)));
    }

    private UUID derniereDemande(Incident incident) {
        return jdbc.queryForObject("SELECT id FROM app.demande_modification WHERE incident_id = ? "
                + "ORDER BY date_demande DESC LIMIT 1", UUID.class, incident.getId());
    }
}
