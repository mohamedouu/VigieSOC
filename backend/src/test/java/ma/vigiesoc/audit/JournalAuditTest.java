package ma.vigiesoc.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import ma.vigiesoc.TestIntegration;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;
import tools.jackson.databind.json.JsonMapper;

/** ES-12 : journal en ajout seul, chaîné, dont toute altération est détectée. */
class JournalAuditTest extends TestIntegration {

    @Autowired
    private JournalAudit journal;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private JsonMapper json;
    private RequestPostProcessor auditeur;

    @BeforeEach
    void auditeur() {
        auditeur = connecte(creerCompte("AUDITEUR", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE audit.evenement SET acteur = 'x'",
            "DELETE FROM audit.evenement",
            "TRUNCATE audit.evenement"})
    void compteDeLApplication_nePeutQueLireEtAjouter(String ordre) {
        ajouter("ligne à protéger");
        assertThatThrownBy(() -> jdbc.execute(ordre)).isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining("permission denied");
    }

    @Test
    void chaineIntacte_apres50Ajouts() throws Exception {
        long avant = verifier().lignesVerifiees();
        IntStream.range(0, 50).forEach(i -> ajouter("ligne " + i));

        VerificationJournalDto resultat = verifier();

        assertThat(resultat.intact()).isTrue();
        assertThat(resultat.premiereLigneAlteree()).isNull();
        assertThat(resultat.lignesVerifiees()).isEqualTo(avant + 1 + 50); // + 1 : la première vérification est journalisée
    }

    @Test
    void chaineIntacte_apres20AjoutsEnParallele() throws Exception {
        try (ExecutorService fils = Executors.newFixedThreadPool(10)) {
            List<Callable<Void>> ajouts = IntStream.range(0, 20).<Callable<Void>>mapToObj(i -> () -> {
                ajouter("parallèle " + i);
                return null;
            }).toList();
            for (Future<Void> ajout : fils.invokeAll(ajouts)) {
                ajout.get(); // lève l'exception si un ajout a échoué
            }
        }
        assertThat(verifier().intact()).isTrue();
    }

    @Test
    void ligneModifiee_estDetecteeAvecSonNumero() throws Exception {
        ajouter("avant");
        long cible = ajouter("cible");
        ajouter("après");

        executerCommeProprietaire("UPDATE audit.evenement SET ressource = 'falsifiée' WHERE numero = ?", cible);
        VerificationJournalDto resultat = verifier();
        executerCommeProprietaire("UPDATE audit.evenement SET ressource = 'cible' WHERE numero = ?", cible);

        assertThat(resultat.intact()).isFalse();
        assertThat(resultat.premiereLigneAlteree()).isEqualTo(cible);
        assertThat(verifier().intact()).isTrue(); // la ligne remise en place, la chaîne est de nouveau valable
    }

    @Test
    void ligneModifieeAvecSonEmpreinteRecalculee_estDetectee_parLaLigneSuivante() throws Exception {
        long cible = ajouter("cible");
        ajouter("après");
        EvenementAudit origine = lire(cible);
        String fausseEmpreinte = new EvenementAudit(cible, origine.horodatage(), "x", origine.action(),
                origine.ressource(), origine.resultat(), origine.details(), origine.hashPrecedent(), null).calculerHash();

        executerCommeProprietaire("UPDATE audit.evenement SET acteur = 'x', hash = ? WHERE numero = ?",
                fausseEmpreinte, cible);
        VerificationJournalDto resultat = verifier();
        executerCommeProprietaire("UPDATE audit.evenement SET acteur = ?, hash = ? WHERE numero = ?",
                origine.acteur(), origine.hash(), cible);

        assertThat(resultat.premiereLigneAlteree()).isEqualTo(cible + 1);
    }

    @Test
    void ligneSupprimeeAuMilieu_estDetectee() throws Exception {
        long cible = ajouter("à supprimer");
        ajouter("après");
        EvenementAudit supprimee = lire(cible);

        executerCommeProprietaire("DELETE FROM audit.evenement WHERE numero = ?", cible);
        VerificationJournalDto resultat = verifier();
        executerCommeProprietaire("""
                INSERT INTO audit.evenement VALUES (?, CAST(? AS timestamptz), ?, ?, ?, ?, ?, ?, ?)
                """, supprimee.numero(), supprimee.horodatage().toString(), supprimee.acteur(), supprimee.action(),
                supprimee.ressource(), supprimee.resultat(), supprimee.details(), supprimee.hashPrecedent(),
                supprimee.hash());

        assertThat(resultat.intact()).isFalse();
        assertThat(resultat.premiereLigneAlteree()).isEqualTo(cible);
        assertThat(verifier().intact()).isTrue();
    }

    @Test
    void champsDecalés_donnentUneEmpreinteDifferente() {
        java.time.Instant date = java.time.Instant.parse("2026-12-30T10:00:00Z");
        EvenementAudit a = new EvenementAudit(1, date, "ab", "c", "r", "SUCCES", null, EvenementAudit.HASH_INITIAL, null);
        EvenementAudit b = new EvenementAudit(1, date, "a", "bc", "r", "SUCCES", null, EvenementAudit.HASH_INITIAL, null);
        assertThat(a.calculerHash()).isNotEqualTo(b.calculerHash()).hasSize(64);
    }

    @Test
    void uneActionSansTransaction_nePeutPasEtreJournalisee() {
        assertThatThrownBy(() -> journal.succes(ActionAudit.JOURNAL_VERIFIE, "x", null))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void consultation_filtreParActionResultatActeurEtPeriode() throws Exception {
        String acteur = "filtre." + System.nanoTime() % 1_000_000;
        transaction.executeWithoutResult(t -> {
            journal.enregistrer(acteur, ActionAudit.LOGIN_SUCCES, "session", ResultatAudit.SUCCES, null);
            journal.enregistrer(acteur, ActionAudit.MFA_ECHEC, "session", ResultatAudit.ECHEC, null);
        });
        mvc.perform(get("/api/audit").param("acteur", acteur).with(auditeur))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.contenu[0].action").value("MFA_ECHEC")); // la plus récente d'abord
        mvc.perform(get("/api/audit").param("acteur", acteur).param("resultat", "SUCCES").with(auditeur))
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/audit").param("acteur", acteur).param("action", "MFA_ECHEC").with(auditeur))
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/audit").param("acteur", acteur).param("fin", "2020-01-01T00:00:00Z").with(auditeur))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/audit").param("taille", "101").with(auditeur)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit").param("acteur", "nul\0").with(auditeur)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit").param("action", "INCONNUE").with(auditeur)).andExpect(status().isBadRequest());
    }

    @Test
    void sansPermission_lectureEtVerificationRefusees_etRefusJournalise() throws Exception {
        Utilisateur analyste = creerCompte("ANALYSTE", NiveauClassification.SECRET);
        mvc.perform(get("/api/audit").with(connecte(analyste)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Accès refusé"));
        mvc.perform(post("/api/audit/verification").with(connecte(analyste))).andExpect(status().isForbidden());
        assertThat(compterAudit("resultat = 'REFUS' AND acteur = ?", analyste.getIdentifiant())).isEqualTo(2);
    }

    private VerificationJournalDto verifier() throws Exception {
        return json.readValue(mvc.perform(post("/api/audit/verification").with(auditeur)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), VerificationJournalDto.class);
    }

    private long ajouter(String ressource) {
        return transaction.execute(t -> {
            journal.enregistrer("test", ActionAudit.INCIDENT_LECTURE, ressource, ResultatAudit.SUCCES, null);
            return jdbc.queryForObject("SELECT max(numero) FROM audit.evenement", Long.class);
        });
    }

    private EvenementAudit lire(long numero) {
        return jdbc.queryForObject("SELECT * FROM audit.evenement WHERE numero = ?", JournalAudit::lire, numero);
    }
}
