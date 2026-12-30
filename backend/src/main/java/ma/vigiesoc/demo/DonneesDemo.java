package ma.vigiesoc.demo;

import static ma.vigiesoc.commun.NiveauClassification.CONFIDENTIEL;
import static ma.vigiesoc.commun.NiveauClassification.INTERNE;
import static ma.vigiesoc.commun.NiveauClassification.SECRET;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import ma.vigiesoc.acces.AccesRefuseException;
import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.audit.ResultatAudit;
import ma.vigiesoc.auth.ConnexionService;
import ma.vigiesoc.auth.ContexteSecuriteRepository;
import ma.vigiesoc.auth.MotsDePasse;
import ma.vigiesoc.auth.PremierAdministrateur;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.commun.DemarrageRefuseException;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.demande.DemandeService;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.ChampModifiable;
import ma.vigiesoc.incident.DeclarationRequete;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.ImpactFonctionnel;
import ma.vigiesoc.incident.ImpactInformation;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.incident.IncidentService;
import ma.vigiesoc.qualification.QualificationRequete;
import ma.vigiesoc.qualification.QualificationService;
import ma.vigiesoc.utilisateur.CreationCompteRequete;
import ma.vigiesoc.utilisateur.ModificationCompteRequete;
import ma.vigiesoc.utilisateur.UtilisateurRepository;
import ma.vigiesoc.utilisateur.UtilisateurService;

/**
 * Comptes et incidents fictifs pour la démonstration (profil « demo », jamais actif par défaut). Tout passe par les
 * services, au nom de chaque personne : les règles, la chronologie et le journal d'audit sont donc les vrais.
 * Chargé une seule fois, dans une base qui ne contient que le premier administrateur, avant l'ouverture du port HTTP.
 */
@Component
@Profile("demo")
class DonneesDemo implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(DonneesDemo.class);

    /** Le scénario se passe le 30 décembre 2026 ; il est décalé en jours entiers pour finir aujourd'hui ou hier. */
    private static final LocalDate JOUR_DU_SCENARIO = LocalDate.of(2026, 12, 30);
    private static final LocalTime FIN_DU_SCENARIO = LocalTime.of(14, 40);
    private static final int PREMIER_NUMERO = 134;

    private static final String FATIMA = "f.elidrissi";
    private static final String RACHID = "r.lahlou";
    private static final String IMANE = "i.sefrioui";
    private static final String YOUSSEF = "y.benali";
    private static final String OMAR = "o.elfassi";
    private static final String SALMA = "s.tazi";
    private static final String NADIA = "n.berrada";
    private static final String KARIM = "k.alaoui";
    private static final String HICHAM = "h.ouazzani";
    private static final String LEILA = "l.chraibi";

    private record Etape(LocalDateTime heure, String qui, Runnable action) {
    }

    private final PremierAdministrateur premierAdministrateur;
    private final UtilisateurRepository utilisateurs;
    private final IncidentRepository incidents;
    private final UtilisateurService comptes;
    private final ConnexionService connexion;
    private final IncidentService traitement;
    private final QualificationService qualification;
    private final DemandeService demandes;
    private final MotsDePasse motsDePasse;
    private final JournalAudit journal;
    private final TransactionOperations transaction;
    private final HorlogeDemo horloge;
    private final String motDePasse;
    private final Duration decalage;

    private final List<Etape> etapes = new ArrayList<>();
    private final Map<String, UUID> idComptes = new HashMap<>();
    private final Map<Integer, UUID> idIncidents = new HashMap<>();

    DonneesDemo(PremierAdministrateur premierAdministrateur, UtilisateurRepository utilisateurs,
                IncidentRepository incidents, UtilisateurService comptes, ConnexionService connexion,
                IncidentService traitement, QualificationService qualification, DemandeService demandes,
                MotsDePasse motsDePasse, JournalAudit journal, TransactionOperations transaction, HorlogeDemo horloge,
                @Value("${VIGIESOC_DEMO_MOT_DE_PASSE}") String motDePasse) {
        this.premierAdministrateur = premierAdministrateur;
        this.utilisateurs = utilisateurs;
        this.incidents = incidents;
        this.comptes = comptes;
        this.connexion = connexion;
        this.traitement = traitement;
        this.qualification = qualification;
        this.demandes = demandes;
        this.motsDePasse = motsDePasse;
        this.journal = journal;
        this.transaction = transaction;
        this.horloge = horloge;
        this.motDePasse = motDePasse;

        LocalDateTime maintenant = LocalDateTime.now(HorlogeDemo.ZONE);
        LocalDate fin = maintenant.toLocalTime().isBefore(FIN_DU_SCENARIO) ? maintenant.toLocalDate().minusDays(1)
                : maintenant.toLocalDate();
        this.decalage = Duration.ofDays(JOUR_DU_SCENARIO.until(fin, ChronoUnit.DAYS));
        reglerHorloge(a(27, "09:00")); // dès maintenant : le premier administrateur est créé avant les autres comptes
    }

    private void reglerHorloge(LocalDateTime heureDuScenario) {
        horloge.regler(heureDuScenario.plus(decalage).atZone(HorlogeDemo.ZONE).toInstant());
    }

    @Override
    public void afterSingletonsInstantiated() {
        try {
            premierAdministrateur.afterSingletonsInstantiated(); // sans effet s'il existe déjà
            if (utilisateurs.count() != 1) {
                LOG.info("Données de démonstration non chargées : la base contient déjà des comptes.");
                return;
            }
            exigerMotDePasseRobuste();
            ecrireLeScenario();
            for (Etape etape : etapes.stream().sorted(Comparator.comparing(Etape::heure)).toList()) {
                reglerHorloge(etape.heure());
                connecter(etape.qui());
                etape.action().run();
            }
            LOG.info("Données de démonstration chargées : {} comptes, {} incidents.", idComptes.size(),
                    idIncidents.size());
        } finally {
            horloge.remettreALHeure();
            SecurityContextHolder.clearContext();
        }
    }

    private void exigerMotDePasseRobuste() {
        try {
            motsDePasse.exigerRobuste(motDePasse, "demo");
        } catch (DonneeInvalideException e) {
            throw new DemarrageRefuseException("VIGIESOC_DEMO_MOT_DE_PASSE est trop faible. " + e.getMessage());
        }
    }

    // --- Scénario ---

    private void ecrireLeScenario() {
        String administrateur = utilisateurs.findAll().getFirst().getIdentifiant();
        compte("09:05", administrateur, HICHAM, "Hicham Ouazzani", "ADMINISTRATEUR", null);
        compte("09:10", HICHAM, KARIM, "Karim Alaoui", "RESPONSABLE", SECRET);
        compte("09:12", HICHAM, NADIA, "Nadia Berrada", "ANALYSTE", SECRET);
        compte("09:14", HICHAM, YOUSSEF, "Youssef Benali", "ANALYSTE", CONFIDENTIEL);
        compte("09:16", HICHAM, SALMA, "Salma Tazi", "ANALYSTE", CONFIDENTIEL);
        compte("09:18", HICHAM, OMAR, "Omar El Fassi", "ANALYSTE", INTERNE);
        compte("09:20", HICHAM, LEILA, "Leïla Chraibi", "AUDITEUR", null);
        compte("09:22", HICHAM, FATIMA, "Fatima Zahra El Idrissi", "DECLARANT", INTERNE);
        compte("09:24", HICHAM, RACHID, "Rachid Lahlou", "DECLARANT", INTERNE);
        compte("09:26", HICHAM, IMANE, "Imane Sefrioui", "DECLARANT", INTERNE);
        // Les références du scénario commencent à 0134 ; cette étape est la dernière avant la première déclaration
        etape(27, "18:00", HICHAM, () -> {
            while (incidents.prochainNumero() < PREMIER_NUMERO - 1) {
                // numéro consommé
            }
        });

        declaration(134, 28, "09:05", IMANE, "Fuite présumée d'un document classifié",
                "Un partenaire m'a envoyé la copie d'une note interne qu'il ne devrait pas avoir.", null,
                CategorieEnisa.INFORMATION_CONTENT_SECURITY, false, ImpactFonctionnel.AUCUN,
                ImpactInformation.DONNEES_INTERNES_SENSIBLES);
        qualification(134, 28, "09:20", KARIM, CategorieEnisa.INFORMATION_CONTENT_SECURITY, Gravite.ELEVEE, SECRET,
                Set.of(), "La note porte une mention de niveau Secret.");
        affectation(134, 28, "09:25", NADIA);
        etape(28, "10:31", NADIA, () -> traitement.demarrer(incident(134)));

        declaration(135, 28, "09:40", YOUSSEF, "Exercice : simulation de rançongiciel",
                "Exercice annuel : des fichiers de test sont chiffrés sur un poste isolé.", "Poste PC-TEST-01",
                CategorieEnisa.MALICIOUS_CODE, true, ImpactFonctionnel.AUCUN, ImpactInformation.AUCUNE);
        qualification(135, 28, "09:50", KARIM, CategorieEnisa.TEST, Gravite.INFO, INTERNE, Set.of("T1486"),
                "Exercice annuel prévu avec la direction.");
        affectation(135, 28, "09:55", OMAR);
        etape(28, "10:05", OMAR, () -> traitement.demarrer(incident(135)));
        etape(28, "12:30", OMAR, () -> traitement.resoudre(incident(135),
                "Le poste a été isolé en 12 minutes et restauré depuis la sauvegarde. Procédure validée."));
        etape(28, "15:02", KARIM, () -> traitement.cloturer(incident(135)));

        declaration(136, 28, "11:20", RACHID, "Tentatives de connexion répétées sur le portail RH",
                "Le portail RH affiche « trop de tentatives » depuis ce matin.", null,
                CategorieEnisa.INTRUSION_ATTEMPTS, false, ImpactFonctionnel.FAIBLE, ImpactInformation.AUCUNE);
        qualification(136, 28, "11:45", SALMA, CategorieEnisa.INTRUSION_ATTEMPTS, Gravite.MOYENNE, INTERNE,
                Set.of("T1110"), null);
        etape(28, "17:20", KARIM, () -> traitement.rejeter(incident(136),
                "Faux positif : une tâche de sauvegarde utilisait un ancien mot de passe."));

        declaration(137, 28, "16:00", SALMA, "Logiciel non autorisé détecté sur 3 postes RH",
                "L'inventaire signale un outil de prise en main à distance installé sans demande.",
                "PC-RH-02, PC-RH-05, PC-RH-09", CategorieEnisa.MALICIOUS_CODE, false, ImpactFonctionnel.FAIBLE,
                ImpactInformation.DONNEES_PERSONNELLES);
        qualification(137, 28, "16:20", YOUSSEF, CategorieEnisa.MALICIOUS_CODE, Gravite.ELEVEE, CONFIDENTIEL,
                Set.of("T1204"), null);
        affectation(137, 28, "16:30", NADIA);
        etape(29, "09:12", NADIA, () -> traitement.demarrer(incident(137)));

        declaration(138, 28, "16:45", OMAR, "Certificat TLS du site public bientôt expiré",
                "Le certificat du site public expire dans 6 jours.", "www.exemple.test", CategorieEnisa.VULNERABLE,
                false, ImpactFonctionnel.AUCUN, ImpactInformation.AUCUNE);
        qualification(138, 28, "17:05", SALMA, CategorieEnisa.VULNERABLE, Gravite.FAIBLE, INTERNE, Set.of(), null);
        affectation(138, 28, "17:10", YOUSSEF);
        etape(29, "08:30", YOUSSEF, () -> traitement.demarrer(incident(138)));
        etape(29, "10:10", YOUSSEF, () -> traitement.resoudre(incident(138),
                "Certificat renouvelé et installé. Une alerte est programmée 30 jours avant la prochaine expiration."));
        etape(29, "11:05", KARIM, () -> traitement.cloturer(incident(138)));

        declaration(139, 29, "09:30", RACHID, "Mot de passe partagé dans une messagerie interne",
                "Un collègue a publié le mot de passe d'une boîte partagée dans un groupe de discussion.", null,
                CategorieEnisa.OTHER, false, ImpactFonctionnel.AUCUN, ImpactInformation.SUSPECTE);
        qualification(139, 29, "09:50", YOUSSEF, CategorieEnisa.OTHER, Gravite.MOYENNE, CONFIDENTIEL, Set.of(), null);
        affectation(139, 29, "10:00", SALMA);
        etape(29, "10:20", SALMA, () -> traitement.demarrer(incident(139)));
        etape(29, "16:40", SALMA, () -> traitement.resoudre(incident(139),
                "Mot de passe changé, message supprimé, aucune connexion anormale trouvée."));

        declaration(140, 29, "14:00", YOUSSEF, "Scan de ports externe bloqué par le pare-feu",
                "Le pare-feu a bloqué un balayage de ports ; le site a été lent pendant quelques minutes.",
                "Source : 198.51.100.23", CategorieEnisa.INFORMATION_GATHERING, false, ImpactFonctionnel.FAIBLE,
                ImpactInformation.AUCUNE);
        qualification(140, 29, "14:20", SALMA, CategorieEnisa.INFORMATION_GATHERING, Gravite.MOYENNE, INTERNE,
                Set.of("T1595"), null);
        affectation(140, 29, "14:30", OMAR);
        etape(29, "15:00", OMAR, () -> traitement.demarrer(incident(140)));
        etape(30, "10:35", OMAR, () -> traitement.resoudre(incident(140),
                "Adresse source bloquée. Aucun service exposé par erreur."));

        declaration(141, 29, "15:10", OMAR, "Compte administrateur utilisé hors horaires",
                "Le compte d'administration du domaine s'est connecté à 03 h 12, sans intervention prévue.",
                "Serveur AD-01", CategorieEnisa.INTRUSIONS, false, ImpactFonctionnel.AUCUN,
                ImpactInformation.IDENTIFIANTS_ADMIN);
        qualification(141, 29, "15:25", YOUSSEF, CategorieEnisa.INTRUSIONS, Gravite.CRITIQUE, CONFIDENTIEL,
                Set.of("T1078"), null);
        affectation(141, 29, "15:30", SALMA);
        affectation(141, 30, "11:35", NADIA);

        declaration(142, 29, "16:10", RACHID, "Antivirus désactivé sur le poste PC-COMPTA-07",
                "Une fenêtre indique que l'antivirus est arrêté. Je ne peux pas le relancer.", "PC-COMPTA-07",
                CategorieEnisa.MALICIOUS_CODE, false, ImpactFonctionnel.FAIBLE, ImpactInformation.AUCUNE);
        qualification(142, 29, "16:30", SALMA, CategorieEnisa.MALICIOUS_CODE, Gravite.MOYENNE, INTERNE,
                Set.of("T1204"), null);
        affectation(142, 29, "16:45", OMAR);
        etape(30, "12:30", OMAR, () -> traitement.demarrer(incident(142)));

        declaration(143, 29, "17:00", YOUSSEF, "2,3 Go envoyés vers un stockage cloud personnel",
                "La sonde réseau signale un envoi important vers un service de stockage personnel.", "PC-ETU-14",
                CategorieEnisa.INFORMATION_CONTENT_SECURITY, false, ImpactFonctionnel.AUCUN,
                ImpactInformation.DONNEES_INTERNES_SENSIBLES);
        qualification(143, 29, "17:15", NADIA, CategorieEnisa.INFORMATION_CONTENT_SECURITY, Gravite.ELEVEE,
                CONFIDENTIEL, Set.of(), null);
        affectation(143, 29, "17:20", SALMA);
        etape(30, "09:30", SALMA, () -> traitement.demarrer(incident(143)));
        etape(30, "13:30", SALMA, () -> traitement.commenter(incident(143),
                "L'envoi vient d'un seul poste. L'accès à ce service est bloqué pendant l'analyse."));

        declaration(144, 29, "17:45", FATIMA, "Clé USB inconnue trouvée en salle de réunion B2",
                "J'ai trouvé une clé USB sans étiquette sur la table après la réunion de 16 h.", null,
                CategorieEnisa.OTHER, false, ImpactFonctionnel.AUCUN, ImpactInformation.SUSPECTE);
        etape(30, "13:32", FATIMA, () -> traitement.commenter(incident(144),
                "La clé est dans mon bureau. Personne ne l'a branchée."));

        declaration(145, 30, "07:30", RACHID, "Faux portail de paie reçu par 14 agents",
                "Plusieurs collègues ont reçu un lien vers une copie du portail de paie. Personne n'a répondu.",
                "Domaine : paie-portail.exemple.test", CategorieEnisa.FRAUD, false, ImpactFonctionnel.FAIBLE,
                ImpactInformation.AUCUNE);
        qualification(145, 30, "13:44", SALMA, CategorieEnisa.FRAUD, Gravite.MOYENNE, INTERNE, Set.of("T1566"), null);

        declaration(146, 30, "08:00", NADIA, "Chiffrement de fichiers sur le serveur FS-02",
                "Les fichiers partagés du serveur FS-02 ont une nouvelle extension et ne s'ouvrent plus.",
                "Serveur FS-02, extension .lock", CategorieEnisa.MALICIOUS_CODE, true, ImpactFonctionnel.CRITIQUE,
                ImpactInformation.DESTRUCTION);
        qualification(146, 30, "14:05", KARIM, CategorieEnisa.MALICIOUS_CODE, Gravite.CRITIQUE, SECRET,
                Set.of("T1486"), "Le serveur contient des dossiers de niveau Secret.");
        affectation(146, 30, "14:07", NADIA);

        declaration(147, 30, "08:14", FATIMA, "Connexions VPN suspectes sur le compte d'un agent",
                "Ce matin, j'ai reçu trois notifications de connexion à mon compte VPN alors que mon ordinateur était "
                        + "éteint. Les connexions ont eu lieu entre 02 h 10 et 02 h 40. Je n'ai donné mon mot de passe "
                        + "à personne.", null, CategorieEnisa.INTRUSIONS, false, ImpactFonctionnel.IMPORTANT,
                ImpactInformation.SUSPECTE);
        qualification(147, 30, "08:31", YOUSSEF, CategorieEnisa.INTRUSIONS, Gravite.ELEVEE, CONFIDENTIEL,
                Set.of("T1078"), null);
        affectation(147, 30, "08:33", YOUSSEF);
        etape(30, "09:02", YOUSSEF, () -> traitement.demarrer(incident(147)));
        etape(30, "10:35", YOUSSEF, () -> {
            traitement.ajouterIndicateur(incident(147), "Adresse IP source", "203.0.113.42");
            traitement.ajouterIndicateur(incident(147), "Compte", FATIMA);
            traitement.ajouterIndicateur(incident(147), "Serveur", "vpn-gw-01.interne.example");
        });
        etape(30, "10:40", YOUSSEF, () -> traitement.commenter(incident(147),
                "47 échecs de connexion depuis la même adresse avant la réussite. Le mot de passe a été réinitialisé et "
                        + "le compte est bloqué."));
        etape(30, "11:05", KARIM, () -> traitement.commenter(incident(147),
                "Vérifie si d'autres comptes ont été visés depuis cette adresse sur les dernières 24 h."));
        etape(30, "11:20", FATIMA, () -> demandes.demander(incident(147), ChampModifiable.DESCRIPTION,
                "Ce matin, j'ai reçu trois notifications de connexion à mon compte VPN. Les connexions ont eu lieu "
                        + "entre 02 h 10 et 03 h 15. J'avais utilisé le même mot de passe sur un site personnel.",
                "J'ai retrouvé une quatrième notification, et j'avais oublié de parler du mot de passe réutilisé."));

        declaration(148, 30, "14:26", FATIMA, "Courriel d'hameçonnage : un agent a saisi son mot de passe",
                "J'ai reçu ce matin un courriel qui semblait venir du service de paie. J'ai cliqué sur le lien et saisi "
                        + "mon mot de passe avant de comprendre que la page était fausse.", null, CategorieEnisa.FRAUD,
                false, ImpactFonctionnel.FAIBLE, ImpactInformation.SUSPECTE);

        // De quoi remplir le journal d'audit : un compte désactivé, un compte verrouillé, deux lectures refusées
        etape(29, "18:00", HICHAM, () -> comptes.modifier(idComptes.get(IMANE),
                new ModificationCompteRequete(null, null, null, null, false)));
        etape(30, "10:12", null, () -> {
            for (int essai = 0; essai < 5; essai++) {
                connexion.verifierMotDePasse(SALMA, motsDePasse.genererTemporaire());
            }
        });
        etape(30, "13:57", OMAR, () -> lectureRefusee(134));
        etape(30, "13:58", OMAR, () -> lectureRefusee(146));
    }

    // --- Petites phrases du scénario ---

    private void compte(String heure, String createur, String identifiant, String nom, String role,
                        NiveauClassification habilitation) {
        etape(27, heure, createur, () -> {
            UUID id = comptes.creer(new CreationCompteRequete(nom, identifiant, identifiant + "@exemple.test", role,
                    habilitation)).utilisateur().id();
            // Mot de passe commun déjà choisi ; la double authentification reste à activer à la première connexion
            String hache = motsDePasse.hacher(motDePasse);
            transaction.executeWithoutResult(t -> utilisateurs.findById(id).orElseThrow().choisirMotDePasse(hache));
            idComptes.put(identifiant, id);
        });
    }

    private void declaration(int numero, int jour, String heure, String qui, String titre, String description,
                             String elements, CategorieEnisa nature, boolean chiffres, ImpactFonctionnel fonctionnel,
                             ImpactInformation information) {
        etape(jour, heure, qui, () -> idIncidents.put(numero, traitement.declarer(new DeclarationRequete(titre,
                description, elements, nature, chiffres, fonctionnel, information)).id()));
    }

    private void qualification(int numero, int jour, String heure, String qui, CategorieEnisa categorie,
                               Gravite gravite, NiveauClassification niveau, Set<String> techniques,
                               String justification) {
        etape(jour, heure, qui, () -> qualification.qualifier(incident(numero),
                new QualificationRequete(categorie, gravite, niveau, techniques, justification)));
    }

    private void affectation(int numero, int jour, String heure, String analyste) {
        etape(jour, heure, KARIM, () -> traitement.affecter(incident(numero), idComptes.get(analyste)));
    }

    /** Le refus est inscrit au journal comme pour une vraie requête. */
    private void lectureRefusee(int numero) {
        try {
            traitement.lire(incident(numero));
        } catch (AccesRefuseException e) {
            journal.enregistrerSeul(e.getAction(), e.getRessource(), ResultatAudit.REFUS, "règle " + e.getRegle());
        }
    }

    private void etape(int jour, String heure, String qui, Runnable action) {
        etapes.add(new Etape(a(jour, heure), qui, action));
    }

    private static LocalDateTime a(int jour, String heure) {
        return JOUR_DU_SCENARIO.withDayOfMonth(jour).atTime(LocalTime.parse(heure));
    }

    private UUID incident(int numero) {
        return idIncidents.get(numero);
    }

    /** Agit au nom de cette personne, avec ses vrais droits lus en base ; null : personne n'est connecté. */
    private void connecter(String identifiant) {
        SecurityContextHolder.clearContext();
        if (identifiant != null) {
            UUID id = utilisateurs.findByIdentifiant(identifiant).orElseThrow().getId();
            SecurityContextHolder.getContext().setAuthentication(ContexteSecuriteRepository.authentifier(
                    UtilisateurConnecte.de(utilisateurs.chercherActifAvecDroits(id).orElseThrow())));
        }
    }
}
