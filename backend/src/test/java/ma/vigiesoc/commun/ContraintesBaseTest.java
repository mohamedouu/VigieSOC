package ma.vigiesoc.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

import ma.vigiesoc.TestIntegration;

/** Défense en profondeur : la base refuse elle-même certaines violations, même si le code oublie une règle. */
class ContraintesBaseTest extends TestIntegration {

    private UUID declarant;
    private UUID analyste;

    @BeforeEach
    void comptes() {
        declarant = creerUtilisateur("DECLARANT");
        analyste = creerUtilisateur("ANALYSTE");
    }

    /** Ces lignes écrites en SQL ne sont pas chiffrées : l'application refuserait de les lire dans les autres tests. */
    @AfterEach
    void supprimerLesLignesDeCeTest() {
        executerCommeProprietaire("DELETE FROM app.demande_modification WHERE demandeur_id = ?", declarant);
        executerCommeProprietaire("DELETE FROM app.incident WHERE declarant_id = ?", declarant);
    }

    @Test
    void rg02_incidentAssigneSansAnalyste_refuse() {
        assertThat(creerIncident("ASSIGNE", "INTERNE", "MOYENNE", analyste, null)).isNotNull();
        assertThatThrownBy(() -> creerIncident("ASSIGNE", "INTERNE", "MOYENNE", null, null))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("rg_02");
        assertThatThrownBy(() -> creerIncident("EN_COURS", "INTERNE", "MOYENNE", null, null))
                .hasMessageContaining("rg_02");
    }

    @Test
    void rg07_clotureParLeDeclarant_refusee() {
        assertThatThrownBy(() -> creerIncident("CLOTURE", "INTERNE", "MOYENNE", analyste, declarant))
                .hasMessageContaining("rg_07");
    }

    @Test
    void rg09_incidentNouveau_toujoursConfidentiel() {
        assertThat(creerIncident("NOUVEAU", "CONFIDENTIEL", null, null, null)).isNotNull();
        assertThatThrownBy(() -> creerIncident("NOUVEAU", "INTERNE", null, null, null)).hasMessageContaining("rg_09");
    }

    @Test
    void rg13_deuxiemeDemandeEnAttente_refusee() {
        UUID incident = creerIncident("NOUVEAU", "CONFIDENTIEL", null, null, null);
        creerDemande(incident, "EN_ATTENTE");
        assertThatThrownBy(() -> creerDemande(incident, "EN_ATTENTE"))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("rg_13");
        creerDemande(incident, "ACCEPTEE"); // les demandes déjà traitées ne comptent pas
    }

    @Test
    void valeurHorsListe_refusee() {
        assertThatThrownBy(() -> creerIncident("PERDU", "INTERNE", "MOYENNE", null, null))
                .hasMessageContaining("incident_statut");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "DELETE FROM app.incident", "DELETE FROM app.utilisateur", "UPDATE app.commentaire SET contenu = 'x'",
            "UPDATE app.evenement_chronologie SET description = 'x'", "UPDATE app.role_permission SET role_code = 'x'",
            "INSERT INTO app.role_permission VALUES ('DECLARANT', 'USER_MANAGE')", "DROP TABLE app.incident",
            "SELECT * FROM app.flyway_schema_history", "CREATE TABLE app.x (a int)"})
    void moindrePrivilege_ordresInterditsAuCompteDeLApplication(String ordre) {
        assertThatThrownBy(() -> jdbc.execute(ordre)).hasStackTraceContaining("ERROR")
                .satisfies(e -> assertThat(e).hasStackTraceContaining(
                        ordre.startsWith("DROP") ? "must be owner" : "permission denied"));
    }

    private UUID creerUtilisateur(String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app.utilisateur (id, identifiant, nom_complet, role_code, habilitation, actif,
                    mot_de_passe_hache, mot_de_passe_temporaire, mfa_active, tentatives_echouees, echecs_mfa, cree_le, version)
                VALUES (?, ?, 'Test', ?, 'INTERNE', true, 'x', true, false, 0, 0, now(), 0)
                """, id, "base-" + id, role);
        return id;
    }

    private UUID creerIncident(String statut, String classification, String gravite, UUID analyste, UUID cloturePar) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app.incident (id, reference, titre, description, fichiers_chiffres, source, classification,
                    gravite, categorie, statut, declarant_id, analyste_id, cloture_par_id, date_declaration,
                    derniere_activite, version)
                VALUES (?, ?, 't', 'd', false, 'DECLARATION', ?, ?, ?, ?, ?, ?, ?, now(), now(), 0)
                """, id, id.toString().substring(0, 18), classification, gravite, gravite == null ? null : "FRAUD",
                statut, declarant, analyste, cloturePar);
        return id;
    }

    private void creerDemande(UUID incident, String statut) {
        jdbc.update("""
                INSERT INTO app.demande_modification (id, incident_id, demandeur_id, champ, nouvelle_valeur, justification,
                    statut, date_demande)
                VALUES (?, ?, ?, 'TITRE', 'n', 'j', ?, now())
                """, UUID.randomUUID(), incident, declarant, statut);
    }
}
