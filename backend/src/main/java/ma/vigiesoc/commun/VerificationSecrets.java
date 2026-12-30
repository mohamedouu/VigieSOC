package ma.vigiesoc.commun;

import java.util.Base64;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Vérifie les secrets obligatoires avant toute autre chose (ES-11, ES-19).
 * Le message nomme la variable, jamais sa valeur.
 */
@Component
class VerificationSecrets implements BeanFactoryPostProcessor, EnvironmentAware {

    private static final int LONGUEUR_MOT_DE_PASSE_BASE = 16;
    private static final int OCTETS_CLE_AES = 32;

    private Environment environnement;

    @Override
    public void setEnvironment(Environment environnement) {
        this.environnement = environnement;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory fabrique) {
        verifierMotDePasse("VIGIESOC_DB_MIGRATION_MOT_DE_PASSE");
        verifierMotDePasse("VIGIESOC_DB_APP_MOT_DE_PASSE");
        verifierCle("VIGIESOC_CLE_CHIFFREMENT");
        if (environnement.matchesProfiles("demo")) {
            lire("VIGIESOC_DEMO_MOT_DE_PASSE"); // sa robustesse est vérifiée au chargement des comptes
        }
    }

    private void verifierMotDePasse(String variable) {
        if (lire(variable).length() < LONGUEUR_MOT_DE_PASSE_BASE) {
            throw new DemarrageRefuseException(
                    variable + " doit contenir au moins " + LONGUEUR_MOT_DE_PASSE_BASE + " caractères.");
        }
    }

    private void verifierCle(String variable) {
        int octets;
        try {
            octets = Base64.getDecoder().decode(lire(variable)).length;
        } catch (IllegalArgumentException e) {
            throw new DemarrageRefuseException(variable + " n'est pas une valeur Base64.");
        }
        if (octets != OCTETS_CLE_AES) {
            throw new DemarrageRefuseException(
                    variable + " doit contenir exactement " + OCTETS_CLE_AES + " octets en Base64.");
        }
    }

    private String lire(String variable) {
        String valeur = environnement.getProperty(variable);
        if (valeur == null || valeur.isBlank()) {
            throw new DemarrageRefuseException("la variable " + variable + " est absente.");
        }
        return valeur.strip();
    }
}
