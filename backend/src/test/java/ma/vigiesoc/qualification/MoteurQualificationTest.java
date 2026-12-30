package ma.vigiesoc.qualification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.ImpactFonctionnel;
import ma.vigiesoc.incident.ImpactInformation;
import ma.vigiesoc.incident.Recuperabilite;
import ma.vigiesoc.qualification.MoteurQualification.Reponses;
import ma.vigiesoc.qualification.MoteurQualification.Resultat;

/** Règles G1 à G7, C1 à C4 et correspondance ENISA / ATT&CK (cahier des charges, § 4.5). */
class MoteurQualificationTest {

    @ParameterizedTest(name = "{4} : {0}, {1}, {2}, {3}")
    @CsvSource(nullValues = "-", delimiter = '|', value = {
            "FRAUD          | CRITIQUE  | AUCUNE                     | -            | CRITIQUE | G1",
            "FRAUD          | AUCUN     | IDENTIFIANTS_ADMIN         | -            | CRITIQUE | G2",
            "FRAUD          | AUCUN     | DESTRUCTION                | -            | CRITIQUE | G2",
            "FRAUD          | AUCUN     | AUCUNE                     | IMPOSSIBLE   | CRITIQUE | G3",
            "FRAUD          | IMPORTANT | AUCUNE                     | -            | ELEVEE   | G4",
            "FRAUD          | AUCUN     | DONNEES_PERSONNELLES       | -            | ELEVEE   | G4",
            "FRAUD          | AUCUN     | DONNEES_INTERNES_SENSIBLES | -            | ELEVEE   | G4",
            "FRAUD          | AUCUN     | AUCUNE                     | ETENDUE      | ELEVEE   | G4",
            "FRAUD          | FAIBLE    | AUCUNE                     | -            | MOYENNE  | G5",
            "FRAUD          | AUCUN     | SUSPECTE                   | -            | MOYENNE  | G5",
            "INTRUSIONS     | AUCUN     | AUCUNE                     | -            | MOYENNE  | G5",
            "MALICIOUS_CODE | AUCUN     | AUCUNE                     | -            | MOYENNE  | G5",
            "FRAUD          | AUCUN     | AUCUNE                     | -            | FAIBLE   | G6",
            "FRAUD          | AUCUN     | AUCUNE                     | REGULIERE    | FAIBLE   | G6",
            "FRAUD          | AUCUN     | AUCUNE                     | AVEC_RENFORT | FAIBLE   | G6",
            "TEST           | AUCUN     | AUCUNE                     | -            | INFO     | G7",
            // Priorités : la plus haute gravité l'emporte, mais G7 passe avant tout
            "INTRUSIONS     | CRITIQUE  | SUSPECTE                   | -            | CRITIQUE | G1",
            "INTRUSIONS     | FAIBLE    | DONNEES_PERSONNELLES       | REGULIERE    | ELEVEE   | G4",
            "TEST           | CRITIQUE  | DESTRUCTION                | IMPOSSIBLE   | INFO     | G7"})
    void gravite(CategorieEnisa q1, ImpactFonctionnel q2, ImpactInformation q3, Recuperabilite q4, Gravite attendue,
                 String regle) {
        Resultat resultat = MoteurQualification.calculer(new Reponses(q1, false, q2, q3, q4));
        assertThat(resultat.gravite()).isEqualTo(attendue);
        assertThat(resultat.regles()).hasSize(2).startsWith(regle); // une règle de gravité, une de classification
        assertThat(MoteurQualification.explication(regle)).isNotBlank();
    }

    @Test
    void plusieursReglesPourLaMemeGravite_toutesCitees() {
        Resultat resultat = MoteurQualification.calculer(new Reponses(CategorieEnisa.FRAUD, false,
                ImpactFonctionnel.CRITIQUE, ImpactInformation.DESTRUCTION, Recuperabilite.IMPOSSIBLE));
        assertThat(resultat.regles()).containsExactly("G1", "G2", "G3", "C1");
    }

    @ParameterizedTest
    @CsvSource({"AUCUN, SUSPECTE, CONFIDENTIEL, C1", "CRITIQUE, DESTRUCTION, CONFIDENTIEL, C1",
            "AUCUN, AUCUNE, INTERNE, C2", "FAIBLE, AUCUNE, INTERNE, C2",
            "IMPORTANT, AUCUNE, CONFIDENTIEL, C3", "CRITIQUE, AUCUNE, CONFIDENTIEL, C3"})
    void classification(ImpactFonctionnel q2, ImpactInformation q3, NiveauClassification attendue, String regle) {
        Resultat resultat = MoteurQualification.calculer(new Reponses(CategorieEnisa.FRAUD, false, q2, q3, null));
        assertThat(resultat.classification()).isEqualTo(attendue);
        assertThat(resultat.regles().getLast()).isEqualTo(regle);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"FRAUD, false, T1566", "MALICIOUS_CODE, false, T1204",
            "MALICIOUS_CODE, true, T1486", "INTRUSIONS, false, T1078", "INTRUSION_ATTEMPTS, false, T1110",
            "AVAILABILITY, false, T1498", "INFORMATION_CONTENT_SECURITY, false, -", "INFORMATION_GATHERING, false, T1595",
            "VULNERABLE, false, -", "ABUSIVE_CONTENT, false, -", "OTHER, false, -", "TEST, false, -",
            "FRAUD, true, T1566"})
    void categorieEtTechnique(CategorieEnisa nature, boolean fichiersChiffres, String technique) {
        Resultat resultat = MoteurQualification.calculer(new Reponses(nature, fichiersChiffres,
                ImpactFonctionnel.AUCUN, ImpactInformation.AUCUNE, null));
        assertThat(resultat.categorie()).isEqualTo(nature);
        assertThat(resultat.technique()).isEqualTo(technique);
    }

    /** C4, RG-16 : 11 catégories × 4 × 6 × 5 réponses (Q4 absente comprise). */
    @Test
    void secretEtPublic_jamaisProposes_surToutesLesCombinaisons() {
        int nombre = 0;
        for (CategorieEnisa q1 : CategorieEnisa.values()) {
            for (ImpactFonctionnel q2 : ImpactFonctionnel.values()) {
                for (ImpactInformation q3 : ImpactInformation.values()) {
                    for (Recuperabilite q4 : avecNul(Recuperabilite.values())) {
                        assertThat(MoteurQualification.calculer(new Reponses(q1, false, q2, q3, q4)).classification())
                                .isIn(NiveauClassification.INTERNE, NiveauClassification.CONFIDENTIEL);
                        nombre++;
                    }
                }
            }
        }
        assertThat(nombre).isEqualTo(11 * 4 * 6 * 5);
    }

    private static List<Recuperabilite> avecNul(Recuperabilite[] valeurs) {
        return Arrays.asList(Arrays.copyOf(valeurs, valeurs.length + 1));
    }
}
