package ma.vigiesoc.qualification;

import static ma.vigiesoc.commun.NiveauClassification.CONFIDENTIEL;
import static ma.vigiesoc.commun.NiveauClassification.INTERNE;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.ImpactFonctionnel;
import ma.vigiesoc.incident.ImpactInformation;
import ma.vigiesoc.incident.Recuperabilite;

/**
 * Calcule une proposition de qualification à partir des réponses aux questions (cahier des charges, § 4.5).
 * Toutes les règles sont dans les tables ci-dessous : pour en changer une, on modifie une seule ligne (ENF-03).
 * Ce moteur ne connaît ni la base de données ni Spring.
 */
public final class MoteurQualification {

    /** Réponses Q1 à Q4 ; Q4 est nulle tant que l'analyste ne l'a pas renseignée. */
    public record Reponses(CategorieEnisa categorie, boolean fichiersChiffres, ImpactFonctionnel fonctionnel,
                           ImpactInformation information, Recuperabilite recuperabilite) {
    }

    /** Une règle : si la condition est vraie, elle propose cette valeur. */
    public record Regle<V>(String code, V valeur, String explication, Predicate<Reponses> condition) {
    }

    /** Valeurs proposées ; « technique » est nulle quand le choix revient à l'analyste. */
    public record Resultat(CategorieEnisa categorie, Gravite gravite, NiveauClassification classification,
                           String technique, List<String> regles) {
    }

    // --- Tables des règles ---

    /** G7 passe avant tout ; ensuite la plus haute gravité l'emporte. */
    private static final List<Regle<Gravite>> GRAVITE = List.of(
            new Regle<>("G7", Gravite.INFO, "exercice ou test",
                    r -> r.categorie() == CategorieEnisa.TEST),
            new Regle<>("G1", Gravite.CRITIQUE, "un service critique est arrêté ou fortement perturbé",
                    r -> r.fonctionnel() == ImpactFonctionnel.CRITIQUE),
            new Regle<>("G2", Gravite.CRITIQUE, "identifiants d'administration touchés ou données détruites",
                    r -> Set.of(ImpactInformation.IDENTIFIANTS_ADMIN, ImpactInformation.DESTRUCTION)
                            .contains(r.information())),
            new Regle<>("G3", Gravite.CRITIQUE, "retour à la normale impossible",
                    r -> r.recuperabilite() == Recuperabilite.IMPOSSIBLE),
            new Regle<>("G4", Gravite.ELEVEE,
                    "service fortement perturbé, données personnelles ou sensibles touchées, ou retour à la normale long",
                    r -> r.fonctionnel() == ImpactFonctionnel.IMPORTANT
                            || Set.of(ImpactInformation.DONNEES_PERSONNELLES,
                                    ImpactInformation.DONNEES_INTERNES_SENSIBLES).contains(r.information())
                            || r.recuperabilite() == Recuperabilite.ETENDUE),
            new Regle<>("G5", Gravite.MOYENNE,
                    "gêne faible au travail, données peut-être touchées, intrusion ou logiciel malveillant",
                    r -> r.fonctionnel() == ImpactFonctionnel.FAIBLE || r.information() == ImpactInformation.SUSPECTE
                            || Set.of(CategorieEnisa.INTRUSIONS, CategorieEnisa.MALICIOUS_CODE).contains(r.categorie())),
            new Regle<>("G6", Gravite.FAIBLE, "aucun impact signalé", r -> true));

    /** La première règle vraie s'applique. C4 (RG-16) : cette table ne contient ni SECRET ni PUBLIC. */
    private static final List<Regle<NiveauClassification>> CLASSIFICATION = List.of(
            new Regle<>("C1", CONFIDENTIEL, "des données ont été touchées, ou peut-être touchées",
                    r -> r.information() != ImpactInformation.AUCUNE),
            new Regle<>("C2", INTERNE, "aucune donnée touchée et peu d'impact sur le travail",
                    r -> Set.of(ImpactFonctionnel.AUCUN, ImpactFonctionnel.FAIBLE).contains(r.fonctionnel())),
            new Regle<>("C3", CONFIDENTIEL, "impact important sur le travail", r -> true));

    /** Technique MITRE ATT&CK par classe ENISA. Une classe absente : le choix revient à l'analyste. */
    private static final Map<CategorieEnisa, String> TECHNIQUE = Map.of(
            CategorieEnisa.FRAUD, "T1566",
            CategorieEnisa.MALICIOUS_CODE, "T1204",
            CategorieEnisa.INTRUSIONS, "T1078",
            CategorieEnisa.INTRUSION_ATTEMPTS, "T1110",
            CategorieEnisa.AVAILABILITY, "T1498",
            CategorieEnisa.INFORMATION_GATHERING, "T1595");
    private static final String TECHNIQUE_FICHIERS_CHIFFRES = "T1486";

    private MoteurQualification() {
    }

    public static Resultat calculer(Reponses r) {
        List<Regle<Gravite>> gravites = reglesDeGravite(r);
        Regle<NiveauClassification> classification = CLASSIFICATION.stream().filter(c -> c.condition().test(r))
                .findFirst().orElseThrow();
        List<String> regles = new ArrayList<>(gravites.stream().map(Regle::code).toList());
        regles.add(classification.code());
        return new Resultat(r.categorie(), gravites.getFirst().valeur(), classification.valeur(), technique(r), regles);
    }

    /** Toutes les règles vraies qui donnent la gravité retenue. */
    private static List<Regle<Gravite>> reglesDeGravite(Reponses r) {
        List<Regle<Gravite>> vraies = GRAVITE.stream().filter(g -> g.condition().test(r)).toList();
        Gravite retenue = vraies.getFirst().valeur(); // la table va de la règle prioritaire à la moins grave
        return vraies.stream().filter(g -> g.valeur() == retenue).toList();
    }

    private static String technique(Reponses r) {
        return r.categorie() == CategorieEnisa.MALICIOUS_CODE && r.fichiersChiffres()
                ? TECHNIQUE_FICHIERS_CHIFFRES : TECHNIQUE.get(r.categorie());
    }

    /** Texte montré à l'analyste pour chaque règle appliquée (ENF-07). */
    public static String explication(String code) {
        return Stream.<Regle<?>>concat(GRAVITE.stream(), CLASSIFICATION.stream())
                .filter(regle -> regle.code().equals(code)).findFirst().orElseThrow().explication();
    }
}
