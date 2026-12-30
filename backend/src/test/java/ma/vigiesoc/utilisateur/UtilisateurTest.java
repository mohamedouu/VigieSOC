package ma.vigiesoc.utilisateur;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import ma.vigiesoc.TestIntegration;
import ma.vigiesoc.auth.ContexteSecuriteRepository;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.commun.ConflitException;
import ma.vigiesoc.commun.NiveauClassification;

/** BF-05, RG-08 et journalisation des comptes. */
@ExtendWith(OutputCaptureExtension.class)
class UtilisateurTest extends TestIntegration {

    @Autowired
    private UtilisateurService service;
    private Utilisateur admin;
    private Utilisateur analyste;

    @BeforeEach
    void comptes() {
        admin = creerCompte("ADMINISTRATEUR", null);
        analyste = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
    }

    @Test
    void creer_montreLeMotDePasseUneSeuleFois_etJamaisDansLesJournaux(CapturedOutput sortie) throws Exception {
        String identifiant = "nouveau." + UUID.randomUUID().toString().substring(0, 8);
        String reponse = creer(identifiant, "ANALYSTE", "\"INTERNE\"").andExpect(status().isCreated())
                .andExpect(jsonPath("$.utilisateur.etat").value("ACTIF"))
                .andExpect(jsonPath("$.utilisateur.mfaActive").value(false))
                .andReturn().getResponse().getContentAsString();
        String motDePasse = JsonPath.read(reponse, "$.motDePasseTemporaire");

        assertThat(motDePasse).hasSize(16);
        Utilisateur compte = utilisateurs.findByIdentifiant(identifiant).orElseThrow();
        assertThat(compte.isMotDePasseTemporaire()).isTrue();
        assertThat(compte.getMotDePasseHache()).startsWith("$argon2id$").doesNotContain(motDePasse);
        assertThat(mvc.perform(get("/api/utilisateurs").param("taille", "100").with(connecte(admin)))
                .andReturn().getResponse().getContentAsString()).doesNotContain(motDePasse, "argon2id");
        assertThat(sortie.getAll()).doesNotContain(motDePasse);
        assertThat(compterAudit("concat_ws(' ', acteur, ressource, details) LIKE ?", "%" + motDePasse + "%")).isZero();
        assertThat(compterAudit("acteur = ? AND action = 'COMPTE_CREE' AND ressource = ? AND details LIKE ?",
                admin.getIdentifiant(), "compte " + identifiant, "%ANALYSTE%INTERNE%")).isEqualTo(1);
    }

    @Test
    void creer_donneesInvalides() throws Exception {
        creer(analyste.getIdentifiant(), "ANALYSTE", "\"INTERNE\"").andExpect(status().isConflict());
        creer("Majuscule", "ANALYSTE", "\"INTERNE\"").andExpect(status().isBadRequest());
        creer("role.inconnu", "ROOT", "\"INTERNE\"").andExpect(status().isBadRequest());
        creer("sans.habilitation", "ANALYSTE", "null").andExpect(status().isBadRequest());
        creer("auditeur.habilite", "AUDITEUR", "\"SECRET\"").andExpect(status().isBadRequest());
        creer("niveau.inconnu", "ANALYSTE", "\"COSMIQUE\"").andExpect(status().isBadRequest());
        creer("role.nul", "ANALYSTE\\u0000", "\"INTERNE\"").andExpect(status().isBadRequest());
        for (String champ : List.of("nomComplet", "email", "role")) {
            modifier(admin, analyste, "{\"%s\":\"a\\u0000@b.test\"}".formatted(champ)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void modifier_roleEtHabilitation_prennentEffetALaRequeteSuivante_etSontJournalises() throws Exception {
        modifier(admin, analyste, "{\"role\":\"RESPONSABLE\",\"habilitation\":\"SECRET\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RESPONSABLE"));

        mvc.perform(get("/api/auth/moi").with(connecte(analyste)))
                .andExpect(jsonPath("$.role").value("RESPONSABLE"))
                .andExpect(jsonPath("$.habilitation").value("SECRET"));
        String ressource = "compte " + analyste.getIdentifiant();
        assertThat(compterAudit("ressource = ? AND action = 'ROLE_MODIFIE' AND details = 'ANALYSTE -> RESPONSABLE'",
                ressource)).isEqualTo(1);
        assertThat(compterAudit("ressource = ? AND action = 'HABILITATION_MODIFIEE' "
                + "AND details = 'CONFIDENTIEL -> SECRET'", ressource)).isEqualTo(1);
    }

    @Test
    void modifier_versUnRoleSansIncident_retireLHabilitation() throws Exception {
        modifier(admin, analyste, "{\"role\":\"AUDITEUR\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.habilitation").value((Object) null));
        modifier(admin, analyste, "{\"role\":\"DECLARANT\"}").andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"role\":\"RESPONSABLE\",\"habilitation\":\"SECRET\"}", "{\"habilitation\":\"SECRET\"}",
            "{\"actif\":false}"})
    void rg08_administrateurSurSonPropreCompte_refuse_etJournalise(String corps) throws Exception {
        modifier(admin, admin, corps).andExpect(status().isForbidden());

        Utilisateur inchange = utilisateurs.findById(admin.getId()).orElseThrow();
        assertThat(inchange.isActif()).isTrue();
        assertThat(inchange.getHabilitation()).isNull();
        assertThat(compterAudit("acteur = ? AND resultat = 'REFUS' AND details LIKE '%RG-08%'", admin.getIdentifiant()))
                .isEqualTo(1);
    }

    @Test
    void rg08_administrateur_peutChangerSonNomEtLeRoleDUnAutre() throws Exception {
        modifier(admin, admin, "{\"nomComplet\":\"Nouveau Nom\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.nomComplet").value("Nouveau Nom"));
        modifier(admin, analyste, "{\"role\":\"DECLARANT\"}").andExpect(status().isOk());
    }

    /** Les deux requêtes ont déjà passé le contrôle de session quand la première est enregistrée. */
    @ParameterizedTest
    @ValueSource(strings = {"DESACTIVER", "CHANGER_DE_ROLE"})
    void deuxAdministrateurs_quiSeRetirentLUnLAutre_ilEnResteUn(String action) throws Exception {
        Utilisateur second = creerCompte("ADMINISTRATEUR", null);
        List<UUID> autres = jdbc.queryForList("SELECT id FROM app.utilisateur WHERE role_code = 'ADMINISTRATEUR' "
                + "AND actif AND id NOT IN (?, ?)", UUID.class, admin.getId(), second.getId());
        ModificationCompteRequete demande = action.equals("DESACTIVER")
                ? new ModificationCompteRequete(null, null, null, null, false)
                : new ModificationCompteRequete(null, null, "AUDITEUR", null, null);
        autres.forEach(id -> jdbc.update("UPDATE app.utilisateur SET actif = false WHERE id = ?", id));
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> resultats = fils.invokeAll(List.of(
                    retirer(admin, second, demande), retirer(second, admin, demande)));
            assertThat(List.of(resultats.get(0).get(), resultats.get(1).get())).containsExactlyInAnyOrder(true, false);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM app.utilisateur WHERE role_code = 'ADMINISTRATEUR' "
                    + "AND actif", Integer.class)).isEqualTo(1);
        } finally {
            autres.forEach(id -> jdbc.update("UPDATE app.utilisateur SET actif = true WHERE id = ?", id));
        }
    }

    private Callable<Boolean> retirer(Utilisateur acteur, Utilisateur cible, ModificationCompteRequete demande) {
        UtilisateurConnecte connecte = UtilisateurConnecte.de(utilisateurs.chercherActifAvecDroits(acteur.getId())
                .orElseThrow());
        return () -> {
            SecurityContextHolder.getContext().setAuthentication(ContexteSecuriteRepository.authentifier(connecte));
            try {
                service.modifier(cible.getId(), demande);
                return true;
            } catch (ConflitException e) {
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    @Test
    void desactiver_puisReactiver() throws Exception {
        modifier(admin, analyste, "{\"actif\":false}").andExpect(jsonPath("$.etat").value("DESACTIVE"));
        mvc.perform(get("/api/auth/moi").with(connecte(analyste))).andExpect(status().isUnauthorized());
        modifier(admin, analyste, "{\"actif\":true}").andExpect(jsonPath("$.etat").value("ACTIF"));
        mvc.perform(get("/api/auth/moi").with(connecte(analyste))).andExpect(status().isOk());
    }

    @Test
    void sansPermission_403_etCompteInconnu_404() throws Exception {
        modifier(analyste, admin, "{\"actif\":false}").andExpect(status().isForbidden());
        mvc.perform(get("/api/utilisateurs").with(connecte(analyste))).andExpect(status().isForbidden());
        mvc.perform(patch("/api/utilisateurs/" + UUID.randomUUID()).with(connecte(admin))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isNotFound());
    }

    private ResultActions creer(String identifiant, String role, String habilitation) throws Exception {
        return mvc.perform(post("/api/utilisateurs").with(connecte(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"nomComplet":"Nouveau Compte","identifiant":"%s","email":"n@exemple.test","role":"%s",
                         "habilitation":%s}""".formatted(identifiant, role, habilitation)));
    }

    private ResultActions modifier(Utilisateur acteur, Utilisateur cible, String corps) throws Exception {
        return mvc.perform(patch("/api/utilisateurs/" + cible.getId()).with(connecte(acteur))
                .contentType(MediaType.APPLICATION_JSON).content(corps));
    }
}
