package ma.vigiesoc.incident;

import static ma.vigiesoc.incident.StatutIncident.ASSIGNE;
import static ma.vigiesoc.incident.StatutIncident.CLOTURE;
import static ma.vigiesoc.incident.StatutIncident.EN_COURS;
import static ma.vigiesoc.incident.StatutIncident.NOUVEAU;
import static ma.vigiesoc.incident.StatutIncident.QUALIFIE;
import static ma.vigiesoc.incident.StatutIncident.REJETE;
import static ma.vigiesoc.incident.StatutIncident.RESOLU;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;

import ma.vigiesoc.TestIncidents;
import ma.vigiesoc.commun.ConflitException;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/** RG-01, RG-02, RG-03, RG-17 et RG-18 : mêmes gardes que les événements du modèle Event-B. */
class CycleDeVieTest {

    private static final Instant AVANT = Instant.parse("2026-12-30T08:00:00Z");
    private static final Instant APRES = Instant.parse("2026-12-30T09:00:00Z");
    private static final Utilisateur ANALYSTE = utilisateur(NiveauClassification.CONFIDENTIEL);
    private static final Utilisateur AUTRE = utilisateur(NiveauClassification.SECRET);

    /** Une action : ce qu'elle fait et, pour chaque statut permis, le statut obtenu. Tout le reste est interdit. */
    private record Action(String nom, Map<StatutIncident, StatutIncident> permis, Consumer<Incident> effet) {
        @Override
        public String toString() {
            return nom;
        }
    }

    private static final Action[] ACTIONS = {
            new Action("qualifier", Map.of(NOUVEAU, QUALIFIE), i -> i.qualifier(CategorieEnisa.FRAUD, Gravite.FAIBLE,
                    NiveauClassification.INTERNE, Set.of(), APRES)),
            new Action("assigner", Map.of(QUALIFIE, ASSIGNE), i -> i.assigner(AUTRE, APRES)),
            new Action("reassigner", Map.of(ASSIGNE, ASSIGNE, EN_COURS, EN_COURS), i -> i.reassigner(AUTRE, APRES)),
            new Action("demarrer", Map.of(ASSIGNE, EN_COURS), i -> i.demarrer(APRES)),
            new Action("escalader", Map.of(EN_COURS, EN_COURS), i -> i.escalader(APRES)),
            new Action("resoudre", Map.of(EN_COURS, RESOLU), i -> i.resoudre(ANALYSTE, "Fait", APRES)),
            new Action("rejeter", Map.of(QUALIFIE, REJETE), i -> i.rejeter("Faux positif", false, APRES)),
            new Action("cloturer", Map.of(RESOLU, CLOTURE), i -> i.cloturer(AUTRE, false, APRES)),
            new Action("reclasser", Map.of(QUALIFIE, QUALIFIE, ASSIGNE, ASSIGNE, EN_COURS, EN_COURS, RESOLU, RESOLU),
                    i -> i.reclasser(NiveauClassification.PUBLIC, null, APRES)),
            new Action("noterActivite", Map.of(NOUVEAU, NOUVEAU, QUALIFIE, QUALIFIE, ASSIGNE, ASSIGNE, EN_COURS,
                    EN_COURS, RESOLU, RESOLU), i -> i.noterActivite(APRES))};

    static Stream<Arguments> toutesLesCombinaisons() {
        return Arrays.stream(StatutIncident.values())
                .flatMap(statut -> Arrays.stream(ACTIONS).map(action -> Arguments.of(statut, action)));
    }

    @ParameterizedTest(name = "{1} sur {0}")
    @MethodSource("toutesLesCombinaisons")
    void rg01_rg03_seulesLesTransitionsPrevuesPassent(StatutIncident statut, Action action) {
        Incident incident = incident(statut, NiveauClassification.INTERNE);
        StatutIncident obtenu = action.permis().get(statut);
        if (obtenu == null) {
            assertThatThrownBy(() -> action.effet().accept(incident)).isInstanceOf(ConflitException.class);
            assertThat(incident).usingRecursiveComparison().isEqualTo(incident(statut, NiveauClassification.INTERNE));
        } else {
            action.effet().accept(incident);
            assertThat(incident.getStatut()).isEqualTo(obtenu);
            assertThat(incident.getDerniereActivite()).isEqualTo(APRES);
        }
    }

    @ParameterizedTest
    @EnumSource(value = StatutIncident.class, names = {"ASSIGNE", "EN_COURS"})
    void rg02_unIncidentEnTraitementAToujoursUnAnalyste(StatutIncident statut) {
        Incident incident = incident(statut, NiveauClassification.INTERNE);
        assertThat(incident.getAnalyste()).isSameAs(ANALYSTE);
        incident.reassigner(AUTRE, APRES);
        assertThat(incident.getAnalyste()).isSameAs(AUTRE);
        assertThatThrownBy(() -> incident.reassigner(AUTRE, APRES)).isInstanceOf(ConflitException.class);
    }

    @Test
    void rg09_unNouvelIncidentEstConfidentiel_sansGraviteNiCategorie() {
        Incident incident = incident(NOUVEAU, null);
        assertThat(incident.getClassification()).isEqualTo(NiveauClassification.CONFIDENTIEL);
        assertThat(incident.getGravite()).isNull();
        assertThat(incident.getCategorie()).isNull();
    }

    @Test
    void rg17_reclasserAuDessusDeLAnalyste_exigeUnAutreAnalysteDansLaMemeAction() {
        Incident incident = incident(EN_COURS, NiveauClassification.INTERNE);
        incident.reclasser(NiveauClassification.CONFIDENTIEL, null, APRES); // l'analyste est encore habilité
        assertThatThrownBy(() -> incident.reclasser(NiveauClassification.SECRET, null, APRES))
                .isInstanceOf(ConflitException.class).hasMessageContaining("habilitation");
        assertThat(incident.getClassification()).isEqualTo(NiveauClassification.CONFIDENTIEL);

        incident.reclasser(NiveauClassification.SECRET, AUTRE, APRES);
        assertThat(incident.getClassification()).isEqualTo(NiveauClassification.SECRET);
        assertThat(incident.getAnalyste()).isSameAs(AUTRE);
        assertThat(incident.getStatut()).isEqualTo(EN_COURS);
    }

    @Test
    void rg18_niClotureNiRejet_avecUneDemandeEnAttente() {
        Incident resolu = incident(RESOLU, NiveauClassification.INTERNE);
        assertThatThrownBy(() -> resolu.cloturer(AUTRE, true, APRES)).isInstanceOf(ConflitException.class);
        assertThat(resolu.getStatut()).isEqualTo(RESOLU);
        Incident qualifie = incident(QUALIFIE, NiveauClassification.INTERNE);
        assertThatThrownBy(() -> qualifie.rejeter("motif", true, APRES)).isInstanceOf(ConflitException.class);
        assertThat(qualifie.getStatut()).isEqualTo(QUALIFIE);
    }

    private static Incident incident(StatutIncident statut, NiveauClassification niveau) {
        return TestIncidents.construire("INC-1", AUTRE, statut, niveau, Gravite.MOYENNE, ANALYSTE, AVANT);
    }

    private static Utilisateur utilisateur(NiveauClassification habilitation) {
        Utilisateur u = new Utilisateur("x", "X", null, null, habilitation, "x", AVANT);
        ReflectionTestUtils.setField(u, "id", UUID.randomUUID());
        return u;
    }
}
