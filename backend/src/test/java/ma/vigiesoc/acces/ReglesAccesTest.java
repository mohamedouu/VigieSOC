package ma.vigiesoc.acces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.TestIncidents;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.utilisateur.Utilisateur;

/** ES-05 : chaque règle ABAC accepte au moins un cas et en refuse au moins un (securite/CONTROLE-ACCES.md, § 3). */
class ReglesAccesTest extends TestIncidents {

    // --- S1 : IDOR ---

    @Test
    void s1_incidentInterdit_memeReponseQuUnIncidentInconnu_etRefusJournalise() throws Exception {
        Incident secret = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.SECRET);
        Utilisateur autreDeclarant = creerCompte("DECLARANT", NiveauClassification.SECRET);
        Utilisateur analysteInterne = creerCompte("ANALYSTE", NiveauClassification.INTERNE);
        UUID inconnu = UUID.randomUUID();

        String corpsInconnu = corps404(lire(analysteInterne, inconnu));
        assertThat(corps404(lire(analysteInterne, secret.getId()))).isEqualTo(corpsInconnu);
        assertThat(corps404(lire(autreDeclarant, secret.getId()))).isEqualTo(corpsInconnu);
        assertThat(corpsInconnu).doesNotContain(inconnu.toString());

        assertThat(compterAudit("acteur = ? AND action = 'INCIDENT_LECTURE' AND ressource = ? AND resultat = 'REFUS' "
                + "AND details LIKE '%A1%'", analysteInterne.getIdentifiant(), secret.getReference())).isEqualTo(1);
        assertThat(compterAudit("acteur = ? AND action = 'INCIDENT_LECTURE' AND ressource = ? AND resultat = 'REFUS' "
                + "AND details LIKE '%A2%'", autreDeclarant.getIdentifiant(), secret.getReference())).isEqualTo(1);
        assertThat(compterAudit("acteur = ? AND ressource LIKE ? AND resultat = 'REFUS'",
                analysteInterne.getIdentifiant(), "%" + inconnu)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"demarrage", "escalade", "resolution", "indicateurs", "commentaires", "reclassement"})
    void s1_aucuneActionNeReveleUnIncidentInterdit(String action) throws Exception {
        Incident secret = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.SECRET);
        String corps = "{\"compteRendu\":\"x\",\"type\":\"x\",\"valeur\":\"x\",\"contenu\":\"x\","
                + "\"classification\":\"PUBLIC\"}";
        String inconnu = corps404(poster(analyste, "/api/incidents/" + UUID.randomUUID() + "/" + action, corps));
        assertThat(corps404(agir(analyste, secret, action, corps))).isEqualTo(inconnu);
    }

    private static String corps404(ResultActions reponse) throws Exception {
        return reponse.andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
    }

    // --- A1 et A2 : lecture ---

    @ParameterizedTest
    @CsvSource({"PUBLIC, INTERNE, 404", "INTERNE, INTERNE, 200", "INTERNE, CONFIDENTIEL, 404",
            "CONFIDENTIEL, CONFIDENTIEL, 200", "CONFIDENTIEL, SECRET, 404", "SECRET, SECRET, 200"})
    void a1_rg04_habilitationAuMoinsEgale(NiveauClassification habilitation, NiveauClassification classification,
                                          int attendu) throws Exception {
        Incident incident = creerIncident(StatutIncident.QUALIFIE, classification);
        lire(creerCompte("ANALYSTE", habilitation), incident.getId()).andExpect(status().is(attendu));
        lire(creerCompte("RESPONSABLE", habilitation), incident.getId()).andExpect(status().is(attendu));
    }

    @Test
    void a1_rg09_incidentNonQualifie_invisiblePourUnAnalysteInterne() throws Exception {
        Incident nouveau = creerIncident(StatutIncident.NOUVEAU, null);
        lire(creerCompte("ANALYSTE", NiveauClassification.INTERNE), nouveau.getId()).andExpect(status().isNotFound());
        lire(analyste, nouveau.getId()).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMINISTRATEUR", "AUDITEUR"})
    void es18_administrateurEtAuditeur_neLisentAucunIncident(String role) throws Exception {
        Incident publicIncident = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.PUBLIC);
        Utilisateur u = creerCompte(role, null);
        lire(u, publicIncident.getId()).andExpect(status().isForbidden());
        mvc.perform(get("/api/incidents").with(connecte(u))).andExpect(status().isForbidden());
    }

    @Test
    void a2_rg05_declarantSansHabilitation_vueLimitee() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.SECRET);
        jdbc.update("UPDATE app.utilisateur SET habilitation = 'SECRET' WHERE id = ?", analyste.getId());
        agir(analyste, incident, "commentaires", "{\"contenu\":\"note du SOC\"}").andExpect(status().isCreated());
        agir(analyste, incident, "indicateurs", "{\"type\":\"IP\",\"valeur\":\"203.0.113.9\"}")
                .andExpect(status().isCreated());
        agir(analyste, incident, "escalade", "").andExpect(status().isNoContent());
        agir(declarant, incident, "commentaires", "{\"contenu\":\"ma precision\"}").andExpect(status().isCreated());
        agir(analyste, incident, "resolution", "{\"compteRendu\":\"analyse secrete\"}")
                .andExpect(status().isNoContent());

        String limitee = lire(declarant, incident.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("RESOLU"))
                .andExpect(jsonPath("$.description").value("Description"))
                .andExpect(jsonPath("$.dateResolution").exists())
                .andExpect(jsonPath("$.commentaires.length()").value(1))
                .andExpect(jsonPath("$.commentaires[0].contenu").value("ma precision"))
                .andExpect(jsonPath("$.chronologie.length()").value(1))
                .andExpect(jsonPath("$.chronologie[0].description").value("L'incident a été résolu"))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Map<String, Object>>read(limitee, "$")).doesNotContainKey("analyse");
        assertThat(JsonPath.<Map<String, Object>>read(limitee, "$.chronologie[0]"))
                .containsOnlyKeys("type", "date", "description");
        assertThat(limitee).doesNotContain("SECRET", "MOYENNE", "gravite", "classification", "categorie", "note du SOC",
                "203.0.113.9", "analyse secrete", analyste.getNomComplet(), analyste.getId().toString());

        // Avec l'habilitation suffisante, le déclarant voit tout
        jdbc.update("UPDATE app.utilisateur SET habilitation = 'SECRET' WHERE id = ?", declarant.getId());
        lire(declarant, incident.getId()).andExpect(jsonPath("$.analyse.classification").value("SECRET"))
                .andExpect(jsonPath("$.commentaires.length()").value(2));
    }

    @Test
    void a1_leDeclarantMembreDuSoc_nAgitPasSurSonIncidentTropClassifie() throws Exception {
        Incident incident = creerIncident(analyste, StatutIncident.QUALIFIE, NiveauClassification.SECRET,
                Gravite.MOYENNE, null);
        lire(analyste, incident.getId()).andExpect(status().isOk()).andExpect(jsonPath("$.analyse").doesNotExist());
        agir(analyste, incident, "reclassement", "{\"classification\":\"PUBLIC\"}").andExpect(status().isForbidden());
    }

    // --- Listes ---

    @Test
    void listes_neRevelentJamaisUnIncidentInterdit() throws Exception {
        Incident confidentiel = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.CONFIDENTIEL);
        Incident interne = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.INTERNE);
        Utilisateur analysteInterne = creerCompte("ANALYSTE", NiveauClassification.INTERNE);
        Utilisateur autreDeclarant = creerCompte("DECLARANT", NiveauClassification.SECRET);

        assertThat(total(analysteInterne, "recherche=" + confidentiel.getReference())).isZero();
        assertThat(total(analysteInterne, "recherche=" + interne.getReference())).isEqualTo(1);
        assertThat(total(analyste, "recherche=" + confidentiel.getReference())).isEqualTo(1);
        assertThat(total(analysteInterne, "classification=CONFIDENTIEL")).isZero();
        assertThat(total(autreDeclarant, "")).isZero();
        assertThat(total(autreDeclarant, "recherche=" + interne.getReference())).isZero();
        assertThat(total(declarant, "")).isEqualTo(2);

        // Le sien reste visible pour un membre du SOC peu habilité
        Incident sien = creerIncident(analysteInterne, StatutIncident.QUALIFIE, NiveauClassification.SECRET,
                Gravite.CRITIQUE, null);
        assertThat(total(analysteInterne, "recherche=" + sien.getReference())).isEqualTo(1);
    }

    @Test
    void listes_niFiltreNiTri_neRevelentLAnalyseAuDeclarant() throws Exception {
        creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.SECRET, Gravite.CRITIQUE, analyste);
        creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.SECRET, Gravite.FAIBLE, analyste);

        String liste = liste(declarant, "");
        assertThat(JsonPath.<Integer>read(liste, "$.total")).isEqualTo(2);
        assertThat(JsonPath.<Map<String, Object>>read(liste, "$.contenu[0]"))
                .containsOnlyKeys("id", "reference", "titre", "statut", "dateDeclaration", "derniereActivite");
        for (String critere : new String[] {"gravite=CRITIQUE", "gravite=FAIBLE", "classification=SECRET",
                "categorie=FRAUD", "nonAssigne=true", "assigneAMoi=true"}) {
            assertThat(total(declarant, critere)).as(critere).isZero();
        }
        assertThat(JsonPath.<Object>read(liste(declarant, "tri=GRAVITE"), "$.contenu[*].reference"))
                .isEqualTo(JsonPath.read(liste(declarant, "tri=GRAVITE&croissant=true"), "$.contenu[*].reference"));
    }

    private String liste(Utilisateur u, String criteres) throws Exception {
        return mvc.perform(get("/api/incidents?" + criteres).with(connecte(u))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private int total(Utilisateur u, String criteres) throws Exception {
        return JsonPath.read(liste(u, criteres), "$.total");
    }

    // --- A3 : seul l'analyste assigné traite ---

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"ASSIGNE | demarrage", "EN_COURS | escalade", "EN_COURS | resolution",
            "EN_COURS | indicateurs"})
    void a3_rg06_seulLAnalysteAssigne(StatutIncident statut, String action) throws Exception {
        Incident incident = creerIncident(statut, NiveauClassification.INTERNE);
        Utilisateur collegue = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        String corps = "{\"compteRendu\":\"x\",\"type\":\"x\",\"valeur\":\"x\"}";

        lire(collegue, incident.getId()).andExpect(status().isOk());
        agir(collegue, incident, action, corps).andExpect(status().isForbidden());
        assertThat(compterAudit("acteur = ? AND ressource = ? AND resultat = 'REFUS' AND details LIKE '%A3%'",
                collegue.getIdentifiant(), incident.getReference())).isEqualTo(1);
        agir(responsable, incident, action, corps).andExpect(status().isForbidden()); // ES-18 : pas la permission
        agir(analyste, incident, action, corps).andExpect(status().is2xxSuccessful());
    }

    // --- A5 : séparation des tâches ---

    @Test
    void a5_rg07_leResponsableNeCloturePas_unIncidentQuIlADeclare() throws Exception {
        Incident sien = creerIncident(responsable, StatutIncident.RESOLU, NiveauClassification.INTERNE,
                Gravite.MOYENNE, analyste);
        agir(responsable, sien, "cloture", "").andExpect(status().isForbidden());
        assertThat(recharger(sien).getStatut()).isEqualTo(StatutIncident.RESOLU);
        agir(creerCompte("RESPONSABLE", NiveauClassification.SECRET), sien, "cloture", "")
                .andExpect(status().isNoContent());
    }

    @Test
    void a5_rg07_unAnalystePromuResponsableNeCloturePas_cequIlAResolu() throws Exception {
        Incident resolu = creerIncident(StatutIncident.RESOLU, NiveauClassification.INTERNE);
        modifierCompte(analyste, "{\"role\":\"RESPONSABLE\"}").andExpect(status().isOk());
        agir(analyste, resolu, "cloture", "").andExpect(status().isForbidden());
        assertThat(recharger(resolu).getStatut()).isEqualTo(StatutIncident.RESOLU);
        agir(responsable, resolu, "cloture", "").andExpect(status().isNoContent());
    }

    // --- A7 : habilitation de l'analyste assigné ---

    @Test
    void a7_rg17_affectation_seulementAUnAnalysteHabilite() throws Exception {
        Incident incident = creerIncident(StatutIncident.QUALIFIE, NiveauClassification.CONFIDENTIEL);
        Utilisateur desactive = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        jdbc.update("UPDATE app.utilisateur SET actif = false WHERE id = ?", desactive.getId());

        affecter(incident, creerCompte("ANALYSTE", NiveauClassification.INTERNE)).andExpect(status().isForbidden());
        affecter(incident, desactive).andExpect(status().isForbidden());
        affecter(incident, responsable).andExpect(status().isForbidden()); // ne traite pas lui-même (ES-18)
        affecter(incident, declarant).andExpect(status().isForbidden());
        agir(responsable, incident, "affectation", "{\"analysteId\":\"" + UUID.randomUUID() + "\"}")
                .andExpect(status().isForbidden());
        assertThat(recharger(incident).getAnalyste()).isNull();

        affecter(incident, analyste).andExpect(status().isNoContent());
        affecter(incident, creerCompte("ANALYSTE", NiveauClassification.PUBLIC)).andExpect(status().isForbidden());
        assertThat(recharger(incident).estAssigneA(analyste.getId())).isTrue();
    }

    @Test
    void a7_rg17_reclassementAuDessusDeLAnalyste() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.INTERNE);
        Utilisateur habilite = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        Utilisateur nonHabilite = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);

        reclasser(responsable, incident, "SECRET", null).andExpect(status().isConflict());
        reclasser(responsable, incident, "SECRET", nonHabilite).andExpect(status().isForbidden());
        assertThat(recharger(incident).getClassification()).isEqualTo(NiveauClassification.INTERNE);

        reclasser(responsable, incident, "SECRET", habilite).andExpect(status().isNoContent());
        assertThat(recharger(incident).getClassification()).isEqualTo(NiveauClassification.SECRET);
        assertThat(recharger(incident).estAssigneA(habilite.getId())).isTrue();
        lire(analyste, incident.getId()).andExpect(status().isNotFound()); // l'ancien analyste ne le voit plus
    }

    @Test
    void reclasser_choisirUnAnalyste_estReserveAuResponsable() throws Exception {
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.INTERNE);
        Utilisateur collegue = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
        reclasser(analyste, incident, "CONFIDENTIEL", collegue).andExpect(status().isForbidden());
        reclasser(analyste, incident, "CONFIDENTIEL", null).andExpect(status().isNoContent());
    }

    // --- A8 : Secret ---

    @Test
    void a8_rg16_seulLeResponsableDonneOuRetireSecret() throws Exception {
        Utilisateur analysteSecret = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        Incident incident = creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL,
                Gravite.MOYENNE, analysteSecret);

        reclasser(analysteSecret, incident, "SECRET", null).andExpect(status().isForbidden());
        reclasser(responsable, incident, "SECRET", null).andExpect(status().isNoContent());
        reclasser(analysteSecret, incident, "INTERNE", null).andExpect(status().isForbidden());
        assertThat(recharger(incident).getClassification()).isEqualTo(NiveauClassification.SECRET);
        reclasser(responsable, incident, "INTERNE", null).andExpect(status().isNoContent());
    }

    // --- RG-19 : rôle et habilitation d'un analyste qui a des incidents ---

    @Test
    void rg19_changementDeRole_refuseTantQuUnIncidentEstEnTraitement() throws Exception {
        Incident premier = creerIncident(StatutIncident.ASSIGNE, NiveauClassification.INTERNE);
        Incident second = creerIncident(StatutIncident.EN_COURS, NiveauClassification.INTERNE);
        Utilisateur collegue = creerCompte("ANALYSTE", NiveauClassification.SECRET);

        modifierCompte(analyste, "{\"role\":\"RESPONSABLE\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("2 incident(s)")));
        affecter(premier, collegue).andExpect(status().isNoContent());
        modifierCompte(analyste, "{\"role\":\"RESPONSABLE\"}").andExpect(status().isConflict());
        agir(analyste, second, "resolution", "{\"compteRendu\":\"x\"}").andExpect(status().isNoContent());
        modifierCompte(analyste, "{\"role\":\"RESPONSABLE\"}").andExpect(status().isOk());
    }

    @Test
    void rg19_habilitation_neDescendPasSousUnIncidentEnTraitement() throws Exception {
        Utilisateur secret = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL, Gravite.FAIBLE, secret);
        creerIncident(declarant, StatutIncident.EN_COURS, NiveauClassification.PUBLIC, Gravite.FAIBLE, secret);

        modifierCompte(secret, "{\"habilitation\":\"INTERNE\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("1 incident(s)")));
        modifierCompte(secret, "{\"habilitation\":\"CONFIDENTIEL\"}").andExpect(status().isOk());
        assertThat(utilisateurs.findById(secret.getId()).orElseThrow().getHabilitation())
                .isEqualTo(NiveauClassification.CONFIDENTIEL);
        modifierCompte(secret, "{\"actif\":false}").andExpect(status().isOk()); // toujours possible
    }

    private ResultActions affecter(Incident incident, Utilisateur a) throws Exception {
        return agir(responsable, incident, "affectation", "{\"analysteId\":\"" + a.getId() + "\"}");
    }

    private ResultActions reclasser(Utilisateur u, Incident incident, String niveau, Utilisateur a) throws Exception {
        return agir(u, incident, "reclassement", "{\"classification\":\"" + niveau + "\""
                + (a == null ? "" : ",\"analysteId\":\"" + a.getId() + "\"") + "}");
    }

    private ResultActions modifierCompte(Utilisateur cible, String corps) throws Exception {
        return mvc.perform(patch("/api/utilisateurs/" + cible.getId())
                .with(connecte(creerCompte("ADMINISTRATEUR", null))).contentType(MediaType.APPLICATION_JSON)
                .content(corps));
    }
}
