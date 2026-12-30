package ma.vigiesoc.auth;

import java.time.Clock;
import java.util.Locale;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.audit.ResultatAudit;
import ma.vigiesoc.commun.DemarrageRefuseException;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.RoleRepository;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/**
 * ES-19 : aucun compte par défaut. Si la base est vide, le premier administrateur est créé avec les valeurs choisies
 * par l'installateur ; son mot de passe est temporaire. Exécuté avant l'ouverture du port HTTP.
 */
@Component
public class PremierAdministrateur implements SmartInitializingSingleton {

    private static final String VARIABLE_IDENTIFIANT = "VIGIESOC_ADMIN_IDENTIFIANT";
    private static final String VARIABLE_MOT_DE_PASSE = "VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL";

    private final UtilisateurRepository utilisateurs;
    private final RoleRepository roles;
    private final MotsDePasse motsDePasse;
    private final JournalAudit journal;
    private final TransactionOperations transaction;
    private final Environment environnement;
    private final Clock horloge;

    PremierAdministrateur(UtilisateurRepository utilisateurs, RoleRepository roles, MotsDePasse motsDePasse,
                          JournalAudit journal, TransactionOperations transaction, Environment environnement,
                          Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.roles = roles;
        this.motsDePasse = motsDePasse;
        this.journal = journal;
        this.transaction = transaction;
        this.environnement = environnement;
        this.horloge = horloge;
    }

    @Override
    public void afterSingletonsInstantiated() {
        transaction.executeWithoutResult(t -> {
            if (utilisateurs.count() == 0) {
                creer();
            }
        });
    }

    private void creer() {
        String identifiant = lire(VARIABLE_IDENTIFIANT).toLowerCase(Locale.ROOT);
        String motDePasse = lire(VARIABLE_MOT_DE_PASSE);
        if (!identifiant.matches("[a-z0-9][a-z0-9._-]{2,49}")) {
            throw new DemarrageRefuseException(VARIABLE_IDENTIFIANT + " n'est pas un identifiant valable.");
        }
        try {
            motsDePasse.exigerRobuste(motDePasse, identifiant);
        } catch (DonneeInvalideException e) {
            throw new DemarrageRefuseException(VARIABLE_MOT_DE_PASSE + " est trop faible. " + e.getMessage());
        }
        utilisateurs.save(new Utilisateur(identifiant, "Administrateur", null,
                roles.findById("ADMINISTRATEUR").orElseThrow(), null, motsDePasse.hacher(motDePasse),
                horloge.instant()));
        journal.enregistrer(null, ActionAudit.COMPTE_CREE, "compte " + identifiant, ResultatAudit.SUCCES,
                "premier administrateur");
    }

    private String lire(String variable) {
        String valeur = environnement.getProperty(variable, "").strip();
        if (valeur.isEmpty()) {
            throw new DemarrageRefuseException(
                    "aucun compte n'existe et la variable " + variable + " est absente.");
        }
        return valeur;
    }
}
