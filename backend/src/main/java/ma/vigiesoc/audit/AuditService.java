package ma.vigiesoc.audit;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.vigiesoc.commun.PageDto;

/** Consultation et vérification du journal d'audit (BF-20, BF-21). */
@Service
public class AuditService {

    private static final int LIGNES_PAR_LECTURE = 1000;

    /** Un filtre absent (null) ne filtre rien. */
    private static final String FILTRES = """
             FROM audit.evenement
            WHERE (CAST(:action AS text) IS NULL OR action = :action)
              AND (CAST(:resultat AS text) IS NULL OR resultat = :resultat)
              AND (CAST(:acteur AS text) IS NULL OR acteur = :acteur)
              AND (CAST(:debut AS timestamptz) IS NULL OR horodatage >= :debut)
              AND (CAST(:fin AS timestamptz) IS NULL OR horodatage < :fin)
            """;

    private final JdbcClient jdbc;
    private final JournalAudit journal;

    AuditService(JdbcClient jdbc, JournalAudit journal) {
        this.jdbc = jdbc;
        this.journal = journal;
    }

    @PreAuthorize("hasAuthority('AUDIT_READ')")
    @Transactional(readOnly = true)
    public PageDto<EvenementAudit> lister(ActionAudit action, ResultatAudit resultat, String acteur, Instant debut,
                                          Instant fin, int page, int taille) {
        List<EvenementAudit> lignes = filtrer("SELECT *" + FILTRES + " ORDER BY numero DESC LIMIT :taille OFFSET :debutPage",
                action, resultat, acteur, debut, fin)
                .param("taille", taille).param("debutPage", (long) page * taille)
                .query(JournalAudit::lire).list();
        long total = filtrer("SELECT count(*)" + FILTRES, action, resultat, acteur, debut, fin)
                .query(Long.class).single();
        return new PageDto<>(lignes, page, taille, total);
    }

    /** Nombre de lignes avec ce résultat depuis cette date, pour le tableau de bord. */
    @PreAuthorize("hasAuthority('AUDIT_READ')")
    @Transactional(readOnly = true)
    public long compter(ResultatAudit resultat, Instant debut) {
        return filtrer("SELECT count(*)" + FILTRES, null, resultat, null, debut, null).query(Long.class).single();
    }

    /** Relit toute la chaîne dans l'ordre et recalcule chaque empreinte. */
    @PreAuthorize("hasAuthority('AUDIT_VERIFY')")
    @Transactional
    public VerificationJournalDto verifier() {
        long numero = 0;
        String hash = EvenementAudit.HASH_INITIAL;
        Long alteree = null;
        List<EvenementAudit> lot;
        do {
            lot = jdbc.sql("SELECT * FROM audit.evenement WHERE numero > :numero ORDER BY numero LIMIT :limite")
                    .param("numero", numero).param("limite", LIGNES_PAR_LECTURE)
                    .query(JournalAudit::lire).list();
            for (EvenementAudit ligne : lot) {
                if (ligne.numero() != numero + 1) {
                    alteree = numero + 1; // cette ligne a été supprimée
                } else if (!ligne.hashPrecedent().equals(hash) || !ligne.calculerHash().equals(ligne.hash())) {
                    alteree = ligne.numero();
                }
                if (alteree != null) {
                    break;
                }
                numero = ligne.numero();
                hash = ligne.hash();
            }
        } while (alteree == null && !lot.isEmpty());

        VerificationJournalDto resultat = new VerificationJournalDto(alteree == null, numero, alteree);
        journal.enregistrer(SecurityContextHolder.getContext().getAuthentication().getName(),
                ActionAudit.JOURNAL_VERIFIE, "journal d'audit",
                resultat.intact() ? ResultatAudit.SUCCES : ResultatAudit.ECHEC,
                resultat.intact() ? "intact, lignes vérifiées : " + numero : "altération à la ligne " + alteree);
        return resultat;
    }

    private JdbcClient.StatementSpec filtrer(String sql, ActionAudit action, ResultatAudit resultat, String acteur,
                                             Instant debut, Instant fin) {
        return jdbc.sql(sql)
                .param("action", action == null ? null : action.name())
                .param("resultat", resultat == null ? null : resultat.name())
                .param("acteur", acteur)
                .param("debut", debut == null ? null : debut.atOffset(ZoneOffset.UTC))
                .param("fin", fin == null ? null : fin.atOffset(ZoneOffset.UTC));
    }
}
