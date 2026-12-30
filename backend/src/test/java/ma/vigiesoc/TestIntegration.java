package ma.vigiesoc;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import jakarta.servlet.http.Cookie;
import ma.vigiesoc.auth.ContexteSecuriteRepository;
import ma.vigiesoc.auth.MotsDePasse;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.RoleRepository;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/**
 * Base des tests d'intégration : l'application complète avec un vrai PostgreSQL.
 * Le script qui crée les comptes est celui de compose.yaml : les tests ont les mêmes droits que l'application réelle.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"logging.level.root=warn", "spring.main.banner-mode=off"})
@AutoConfigureMockMvc
@Import(HorlogeTest.Configuration.class)
public abstract class TestIntegration {

    protected static final String MDP_MIGRATION = secretAleatoire();
    private static final String MDP_APP = secretAleatoire();
    private static final String CLE = secretAleatoire();

    protected static final PostgreSQLContainer BASE = demarrerUneBase();

    /** Nouvelle base vide, préparée par le même script que dans compose.yaml. */
    protected static PostgreSQLContainer demarrerUneBase() {
        PostgreSQLContainer base = new PostgreSQLContainer("postgres:18.7-alpine")
                .withDatabaseName("vigiesoc")
                .withEnv("VIGIESOC_DB_MIGRATION_MOT_DE_PASSE", MDP_MIGRATION)
                .withEnv("VIGIESOC_DB_APP_MOT_DE_PASSE", MDP_APP)
                .withCopyFileToContainer(MountableFile.forHostPath("base-de-donnees/01-comptes.sh"),
                        "/docker-entrypoint-initdb.d/01-comptes.sh");
        base.start();
        return base;
    }

    protected static final String ADMIN = "premier.admin";
    protected static final String MDP_ADMIN = secretAleatoire();
    /** Mot de passe des comptes créés par les tests ; haché une seule fois, car Argon2 est volontairement lent. */
    protected static final String MDP = "phrase de passe des tests";
    private static String mdpHache;

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected HorlogeTest horloge;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected UtilisateurRepository utilisateurs;
    @Autowired
    protected RoleRepository roles;
    @Autowired
    private MotsDePasse motsDePasse;

    @AfterEach
    void remettreLHeure() {
        horloge.remettreALHeure();
    }

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry registre) {
        configurer(registre, BASE);
    }

    protected static void configurer(DynamicPropertyRegistry registre, PostgreSQLContainer base) {
        registre.add("VIGIESOC_DB_URL", base::getJdbcUrl);
        registre.add("VIGIESOC_DB_MIGRATION_MOT_DE_PASSE", () -> MDP_MIGRATION);
        registre.add("VIGIESOC_DB_APP_MOT_DE_PASSE", () -> MDP_APP);
        registre.add("VIGIESOC_CLE_CHIFFREMENT", () -> CLE);
        registre.add("VIGIESOC_ADMIN_IDENTIFIANT", () -> ADMIN);
        registre.add("VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL", () -> MDP_ADMIN);
    }

    /** Compte actif, avec un mot de passe déjà choisi ({@link #MDP}) et sans MFA. */
    protected Utilisateur creerCompte(String role, NiveauClassification habilitation) {
        if (mdpHache == null) {
            mdpHache = motsDePasse.hacher(MDP);
        }
        String identifiant = role.toLowerCase(Locale.ROOT) + "." + UUID.randomUUID().toString().substring(0, 8);
        Utilisateur compte = new Utilisateur(identifiant, "Test " + identifiant, identifiant + "@exemple.test",
                roles.findById(role).orElseThrow(), habilitation, "à remplacer", horloge.instant());
        compte.choisirMotDePasse(mdpHache);
        return utilisateurs.save(compte);
    }

    /** Requête d'un utilisateur qui a validé sa MFA : ses droits sont relus en base, comme dans l'application réelle. */
    protected static RequestPostProcessor connecte(Utilisateur compte) {
        return requete -> {
            requete.getSession(true).setAttribute(ContexteSecuriteRepository.ATTRIBUT_UTILISATEUR, compte.getId());
            return jetonCsrf().postProcessRequest(requete);
        };
    }

    /**
     * Cookie et en-tête, comme le navigateur. L'outil csrf() de Spring n'est pas utilisé : il remplace le vrai
     * contrôle CSRF dans l'application partagée par tous les tests.
     */
    protected static RequestPostProcessor jetonCsrf() {
        return requete -> {
            requete.setCookies(new Cookie("XSRF-TOKEN", "jeton-de-test"));
            requete.addHeader("X-XSRF-TOKEN", "jeton-de-test");
            return requete;
        };
    }

    protected long compterAudit(String condition, Object... parametres) {
        return jdbc.queryForObject("SELECT count(*) FROM audit.evenement WHERE " + condition, Long.class, parametres);
    }

    /** Connexion directe avec le compte propriétaire : simule quelqu'un qui a accès à la base. */
    protected static int executerCommeProprietaire(String sql, Object... parametres) {
        try (Connection connexion = DriverManager.getConnection(BASE.getJdbcUrl(), "vigiesoc_migration", MDP_MIGRATION);
                PreparedStatement ordre = connexion.prepareStatement(sql)) {
            for (int i = 0; i < parametres.length; i++) {
                ordre.setObject(i + 1, parametres[i]);
            }
            return ordre.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    protected static String secretAleatoire() {
        byte[] octets = new byte[32];
        new SecureRandom().nextBytes(octets);
        return Base64.getEncoder().encodeToString(octets);
    }
}
