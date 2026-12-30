package ma.vigiesoc.supervision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.TestIncidents;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.utilisateur.Utilisateur;

/** BF-19 : les chiffres sont limités à ce que la personne peut lire. La base contient aussi d'autres incidents. */
class TableauDeBordTest extends TestIncidents {

    @Test
    void unIncidentInterdit_nEstJamaisCompte() throws Exception {
        List<String> chiffres = List.of("$.incidents.ouverts", "$.incidents.aAssigner", "$.incidents.aCloturer",
                "$.incidents.declaresParJour[6].nombre", "$.incidents.ouvertsParGravite.CRITIQUE");
        List<Integer> avantAnalyste = lireTous(analyste, chiffres);
        List<Integer> avantResponsable = lireTous(responsable, chiffres);

        Utilisateur nadia = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        creerIncident(declarant, StatutIncident.QUALIFIE, NiveauClassification.SECRET, Gravite.CRITIQUE, null);
        creerIncident(declarant, StatutIncident.RESOLU, NiveauClassification.SECRET, Gravite.CRITIQUE, nadia);

        assertThat(lireTous(analyste, chiffres)).isEqualTo(avantAnalyste); // habilitation Confidentiel
        assertThat(lireTous(responsable, chiffres)).containsExactly(avantResponsable.get(0) + 2,
                avantResponsable.get(1) + 1, avantResponsable.get(2) + 1, avantResponsable.get(3) + 2,
                avantResponsable.get(4) + 2);
    }

    /** RG-05 : le déclarant voit ses incidents, mais pas la gravité donnée par le SOC à un incident Confidentiel. */
    @Test
    void declarant_seulementSesIncidents_sansLaGravite() throws Exception {
        creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        creerIncident(StatutIncident.EN_COURS, NiveauClassification.INTERNE);
        creerIncident(StatutIncident.CLOTURE, NiveauClassification.INTERNE);
        creerIncident(creerCompte("DECLARANT", NiveauClassification.INTERNE), StatutIncident.EN_COURS,
                NiveauClassification.INTERNE, Gravite.MOYENNE, analyste);

        DocumentContext tableau = tableau(declarant);
        assertThat(tableau.<Integer>read("$.incidents.ouverts")).isEqualTo(2);
        assertThat(tableau.<Integer>read("$.incidents.declaresParJour[6].nombre")).isEqualTo(3);
        assertThat(tableau.<Integer>read("$.incidents.ouvertsParGravite.MOYENNE")).isEqualTo(1);
        assertThat(tableau.<List<?>>read("$.incidents.aTraiter")).isEmpty();
        assertThat(tableau.<Object>read("$.incidents.delaiMoyenMinutes")).isEqualTo(0);
        assertThat(tableau.<Object>read("$.incidents.delaiMoyenSemainePrecedenteMinutes")).isNull();
    }

    @Test
    void delaiMoyen_etSemainePrecedente() throws Exception {
        horloge.figer();
        Utilisateur auteur = creerCompte("DECLARANT", NiveauClassification.CONFIDENTIEL);
        Incident incident = creerIncident(auteur, StatutIncident.EN_COURS, NiveauClassification.INTERNE,
                Gravite.MOYENNE, analyste);
        horloge.avancer(Duration.ofMinutes(340));
        agir(analyste, incident, "resolution", "{\"compteRendu\":\"Fait\"}").andExpect(status().isNoContent());
        horloge.avancer(Duration.ofMinutes(1));
        assertThat(tableau(auteur).<Integer>read("$.incidents.delaiMoyenMinutes")).isEqualTo(340);

        horloge.avancer(Duration.ofDays(8));
        DocumentContext plusTard = tableau(auteur);
        assertThat(plusTard.<Object>read("$.incidents.delaiMoyenMinutes")).isNull();
        assertThat(plusTard.<Integer>read("$.incidents.delaiMoyenSemainePrecedenteMinutes")).isEqualTo(340);
        assertThat(plusTard.<List<Integer>>read("$.incidents.declaresParJour[*].nombre")).containsOnly(0);
    }

    @Test
    void aTraiter_selonLeRole_duPlusGraveAuMoinsGrave() throws Exception {
        horloge.avancer(Duration.ofDays(1)); // devant les incidents des autres tests, à gravité égale
        Incident critique = creerIncident(declarant, StatutIncident.ASSIGNE, NiveauClassification.CONFIDENTIEL,
                Gravite.CRITIQUE, analyste);
        Incident moyen = creerIncident(StatutIncident.EN_COURS, NiveauClassification.CONFIDENTIEL);
        String chemin = "$.incidents.aTraiter[*].reference";

        assertThat(tableau(analyste).<List<String>>read(chemin)).startsWith(critique.getReference(),
                moyen.getReference()).hasSizeLessThanOrEqualTo(5);
        assertThat(tableau(creerCompte("ANALYSTE", NiveauClassification.SECRET)).<List<String>>read(chemin))
                .doesNotContain(critique.getReference(), moyen.getReference()); // assignés à quelqu'un d'autre
        assertThat(tableau(responsable).<List<String>>read(chemin)).startsWith(critique.getReference())
                .doesNotContain(moyen.getReference()); // déjà pris en charge
    }

    @Test
    void administrateur_comptesParEtat_etAucunIncident() throws Exception {
        Utilisateur admin = creerCompte("ADMINISTRATEUR", null);
        List<String> etats = List.of("$.comptes.ACTIF", "$.comptes.VERROUILLE", "$.comptes.DESACTIVE");
        List<Integer> avant = lireTous(admin, etats);

        creerCompte("DECLARANT", NiveauClassification.INTERNE);
        Utilisateur verrouille = creerCompte("DECLARANT", NiveauClassification.INTERNE);
        for (int i = 0; i < 5; i++) {
            verrouille.noterEchecMotDePasse(horloge.instant());
        }
        utilisateurs.save(verrouille);
        jdbc.update("UPDATE app.utilisateur SET actif = false WHERE id = ?",
                creerCompte("DECLARANT", NiveauClassification.INTERNE).getId());

        assertThat(lireTous(admin, etats)).containsExactly(avant.get(0) + 1, avant.get(1) + 1, avant.get(2) + 1);
        assertThat(tableau(admin).<Object>read("$").toString()).doesNotContain("incidents", "journal24h");
    }

    @Test
    void auditeur_refusEtEchecsDesDernieres24Heures() throws Exception {
        horloge.avancer(Duration.ofDays(30)); // aucun événement des autres tests dans les dernières 24 heures
        Utilisateur auditeur = creerCompte("AUDITEUR", null);
        Incident incident = creerIncident(StatutIncident.EN_COURS, NiveauClassification.SECRET);
        lire(creerCompte("DECLARANT", NiveauClassification.SECRET), incident.getId())
                .andExpect(status().isNotFound());

        DocumentContext tableau = tableau(auditeur);
        assertThat(tableau.<Integer>read("$.journal24h.REFUS")).isEqualTo(1);
        assertThat(tableau.<Integer>read("$.journal24h.ECHEC")).isZero();
        assertThat(tableau.<Object>read("$").toString()).doesNotContain("incidents", "comptes");

        horloge.avancer(Duration.ofHours(25));
        assertThat(tableau(auditeur).<Integer>read("$.journal24h.REFUS")).isZero();
    }

    private List<Integer> lireTous(Utilisateur u, List<String> chemins) throws Exception {
        DocumentContext tableau = tableau(u);
        return chemins.stream().map(c -> tableau.<Integer>read(c)).toList();
    }

    private DocumentContext tableau(Utilisateur u) throws Exception {
        return JsonPath.parse(mvc.perform(get("/api/tableau-de-bord").with(connecte(u))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }
}
