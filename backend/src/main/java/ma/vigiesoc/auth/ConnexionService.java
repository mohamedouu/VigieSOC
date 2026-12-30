package ma.vigiesoc.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.audit.ResultatAudit;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** Étapes de la connexion (diagramme de séquence 04). */
@Service
public class ConnexionService {

    private final UtilisateurRepository utilisateurs;
    private final MotsDePasse motsDePasse;
    private final JournalAudit journal;
    private final TransactionOperations transaction;
    private final Clock horloge;

    ConnexionService(UtilisateurRepository utilisateurs, MotsDePasse motsDePasse, JournalAudit journal,
                     TransactionOperations transaction, Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.motsDePasse = motsDePasse;
        this.journal = journal;
        this.transaction = transaction;
        this.horloge = horloge;
    }

    /** Mot de passe accepté : le compte et l'étape suivante. */
    public record MotDePasseAccepte(UUID utilisateurId, EtapeConnexion etape) {
    }

    /**
     * Vide si la connexion est refusée, quelle que soit la raison : la réponse ne dit pas si le compte existe, s'il est
     * verrouillé ou désactivé (ES-03). Le calcul Argon2id est toujours fait, hors transaction car il est lent. La
     * décision est prise ensuite, compte verrouillé en base : des essais simultanés sont tous comptés.
     */
    public Optional<MotDePasseAccepte> verifierMotDePasse(String identifiant, String motDePasse) {
        Utilisateur trouve = utilisateurs.findByIdentifiant(identifiant.strip().toLowerCase(Locale.ROOT)).orElse(null);
        boolean juste = motsDePasse.verifier(motDePasse, trouve == null ? null : trouve.getMotDePasseHache());
        return transaction.execute(t -> decider(trouve == null ? null : trouve.getId(), juste));
    }

    private Optional<MotDePasseAccepte> decider(UUID id, boolean motDePasseJuste) {
        Instant maintenant = horloge.instant();
        if (id == null) {
            // L'identifiant saisi n'est pas recopié : c'est parfois un mot de passe tapé dans le mauvais champ
            journaliser(ActionAudit.LOGIN_ECHEC, "compte inconnu", ResultatAudit.ECHEC);
            return Optional.empty();
        }
        Utilisateur compte = utilisateurs.chercherEtVerrouiller(id).orElseThrow();
        if (compte.estVerrouille(maintenant)) {
            journaliser(ActionAudit.LOGIN_REFUSE_COMPTE_VERROUILLE, ressource(compte), ResultatAudit.REFUS);
            return Optional.empty();
        }
        if (!compte.isActif()) {
            journaliser(ActionAudit.LOGIN_REFUSE_COMPTE_DESACTIVE, ressource(compte), ResultatAudit.REFUS);
            return Optional.empty();
        }
        if (!motDePasseJuste) {
            boolean verrouille = compte.noterEchecMotDePasse(maintenant);
            journaliser(ActionAudit.LOGIN_ECHEC, ressource(compte), ResultatAudit.ECHEC);
            if (verrouille) {
                journaliser(ActionAudit.COMPTE_VERROUILLE, ressource(compte), ResultatAudit.REFUS);
            }
            return Optional.empty();
        }
        return Optional.of(new MotDePasseAccepte(id, etapeSuivante(compte)));
    }

    /** Remplace le mot de passe temporaire. Renvoie l'étape suivante. */
    @Transactional
    public EtapeConnexion changerMotDePasse(UUID utilisateurId, String nouveau) {
        Utilisateur compte = compteEnConnexion(utilisateurId, EtapeConnexion.CHANGER_MOT_DE_PASSE);
        motsDePasse.exigerRobuste(nouveau, compte.getIdentifiant());
        if (motsDePasse.verifier(nouveau, compte.getMotDePasseHache())) {
            throw new DonneeInvalideException("Le nouveau mot de passe doit être différent de l'ancien.");
        }
        compte.choisirMotDePasse(motsDePasse.hacher(nouveau));
        journal.enregistrer(compte.getIdentifiant(), ActionAudit.MOT_DE_PASSE_MODIFIE, ressource(compte),
                ResultatAudit.SUCCES, null);
        return etapeSuivante(compte);
    }

    /** Clé à enregistrer dans l'application d'authentification. */
    public record Enrolement(String secret, String uri) {
        @Override
        public String toString() {
            return "Enrolement[masqué]";
        }
    }

    /** Un compte déjà enrôlé n'est plus à cette étape : il ne peut pas obtenir un nouveau secret. */
    @Transactional
    public Enrolement enrolerMfa(UUID utilisateurId) {
        Utilisateur compte = compteEnConnexion(utilisateurId, EtapeConnexion.ENROLER_MFA);
        String secret = Totp.genererSecret();
        compte.preparerMfa(secret);
        return new Enrolement(secret, Totp.uri(compte.getIdentifiant(), secret));
    }

    public enum ResultatCode {
        ACCEPTE, REFUSE, VERROUILLE
    }

    /**
     * Dernière étape, pour l'activation (ENROLER_MFA) comme pour la connexion (CODE_MFA). Un échec est renvoyé et non
     * levé en exception : la transaction doit enregistrer le compteur d'échecs.
     */
    @Transactional
    public ResultatCode verifierCode(UUID utilisateurId, EtapeConnexion etape, String code) {
        Instant maintenant = horloge.instant();
        Utilisateur compte = compteEnConnexion(utilisateurId, etape);
        if (compte.getSecretTotp() == null) {
            return ResultatCode.REFUSE; // activation demandée avant l'enrôlement
        }
        OptionalLong pas = Totp.verifier(compte.getSecretTotp(), code, maintenant, compte.getDernierPasTotp());
        if (pas.isEmpty()) {
            boolean verrouille = compte.noterEchecMfa(maintenant);
            journaliser(ActionAudit.MFA_ECHEC, ressource(compte), ResultatAudit.ECHEC);
            if (verrouille) {
                journaliser(ActionAudit.COMPTE_VERROUILLE, ressource(compte), ResultatAudit.REFUS);
            }
            return verrouille ? ResultatCode.VERROUILLE : ResultatCode.REFUSE;
        }
        if (etape == EtapeConnexion.ENROLER_MFA) {
            compte.activerMfa();
            journal.enregistrer(compte.getIdentifiant(), ActionAudit.MFA_ACTIVEE, ressource(compte),
                    ResultatAudit.SUCCES, null);
        }
        compte.noterConnexionReussie(pas.getAsLong());
        journal.enregistrer(compte.getIdentifiant(), ActionAudit.LOGIN_SUCCES, ressource(compte),
                ResultatAudit.SUCCES, null);
        return ResultatCode.ACCEPTE;
    }

    @Transactional
    public void deconnecter() {
        journal.succes(ActionAudit.DECONNEXION, "session", null);
    }

    /** Entre deux étapes, le compte peut avoir été désactivé, verrouillé, ou avoir avancé dans une autre session. */
    private Utilisateur compteEnConnexion(UUID id, EtapeConnexion etape) {
        return utilisateurs.chercherEtVerrouiller(id)
                .filter(compte -> compte.isActif() && !compte.estVerrouille(horloge.instant())
                        && etapeSuivante(compte) == etape)
                .orElseThrow(() -> new NonAuthentifieException("Votre session a expiré. Reconnectez-vous."));
    }

    private static EtapeConnexion etapeSuivante(Utilisateur compte) {
        if (compte.isMotDePasseTemporaire()) {
            return EtapeConnexion.CHANGER_MOT_DE_PASSE;
        }
        return compte.isMfaActive() ? EtapeConnexion.CODE_MFA : EtapeConnexion.ENROLER_MFA;
    }

    /** Pas d'acteur : tant que la MFA n'est pas validée, on ne sait pas qui est vraiment là. */
    private void journaliser(ActionAudit action, String ressource, ResultatAudit resultat) {
        journal.enregistrer(null, action, ressource, resultat, null);
    }

    private static String ressource(Utilisateur compte) {
        return "compte " + compte.getIdentifiant();
    }
}
