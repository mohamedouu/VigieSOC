package ma.vigiesoc.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ajout dans le journal d'audit. Jamais de mot de passe, de code, de secret ni de texte saisi librement ici.
 * <p>
 * Une même requête n'utilise jamais {@link #enregistrer} et {@link #enregistrerSeul} ensemble : la deuxième
 * transaction attendrait le verrou de la première, sans fin.
 */
@Service
public class JournalAudit {

    /** Numéro choisi pour le verrou PostgreSQL du journal. */
    private static final long VERROU = 20_261_230L;

    private final JdbcClient jdbc;
    private final Clock horloge;

    JournalAudit(JdbcClient jdbc, Clock horloge) {
        this.jdbc = jdbc;
        this.horloge = horloge;
    }

    /** Action réussie de l'utilisateur connecté, dans la transaction de l'action : les deux ou aucune. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void succes(ActionAudit action, String ressource, String details) {
        ajouter(acteurConnecte(), action, ressource, ResultatAudit.SUCCES, details);
    }

    /** Même règle que {@link #succes}, pour les cas où l'acteur n'est pas l'utilisateur connecté (connexion). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enregistrer(String acteur, ActionAudit action, String ressource, ResultatAudit resultat,
                            String details) {
        ajouter(acteur, action, ressource, resultat, details);
    }

    /** Refus ou échec : écrit dans sa propre transaction, car celle de l'action est annulée. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enregistrerSeul(ActionAudit action, String ressource, ResultatAudit resultat, String details) {
        ajouter(acteurConnecte(), action, ressource, resultat, details);
    }

    private void ajouter(String acteur, ActionAudit action, String ressource, ResultatAudit resultat, String details) {
        // Une seule écriture à la fois : deux lignes ne peuvent pas avoir la même empreinte précédente.
        // Le verrou est rendu par PostgreSQL à la fin de la transaction.
        jdbc.sql("SELECT pg_advisory_xact_lock(:verrou)").param("verrou", VERROU).query((ligne, n) -> n).single();

        EvenementAudit derniere = jdbc.sql("SELECT * FROM audit.evenement ORDER BY numero DESC LIMIT 1")
                .query(JournalAudit::lire).optional().orElse(null);
        EvenementAudit nouvelle = EvenementAudit.suivant(
                derniere == null ? 1 : derniere.numero() + 1, horloge.instant(), acteur, action, ressource, resultat,
                details, derniere == null ? EvenementAudit.HASH_INITIAL : derniere.hash());

        jdbc.sql("""
                INSERT INTO audit.evenement
                    (numero, horodatage, acteur, action, ressource, resultat, details, hash_precedent, hash)
                VALUES (:numero, :horodatage, :acteur, :action, :ressource, :resultat, :details, :hashPrecedent, :hash)
                """)
                .param("numero", nouvelle.numero())
                .param("horodatage", nouvelle.horodatage().atOffset(ZoneOffset.UTC))
                .param("acteur", nouvelle.acteur())
                .param("action", nouvelle.action())
                .param("ressource", nouvelle.ressource())
                .param("resultat", nouvelle.resultat())
                .param("details", nouvelle.details())
                .param("hashPrecedent", nouvelle.hashPrecedent())
                .param("hash", nouvelle.hash())
                .update();
    }

    static EvenementAudit lire(ResultSet ligne, int numeroLigne) throws SQLException {
        return new EvenementAudit(ligne.getLong("numero"),
                ligne.getObject("horodatage", OffsetDateTime.class).toInstant(), ligne.getString("acteur"),
                ligne.getString("action"), ligne.getString("ressource"),
                ligne.getString("resultat"), ligne.getString("details"),
                ligne.getString("hash_precedent"), ligne.getString("hash"));
    }

    private static String acteurConnecte() {
        Authentication connexion = SecurityContextHolder.getContext().getAuthentication();
        return connexion == null || connexion instanceof AnonymousAuthenticationToken ? null : connexion.getName();
    }
}
