package ma.vigiesoc.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

/**
 * Une ligne du journal d'audit. Chaque ligne contient l'empreinte de la précédente : modifier ou supprimer une ligne
 * casse la chaîne (ES-12).
 */
public record EvenementAudit(long numero, Instant horodatage, String acteur, String action, String ressource,
                             String resultat, String details, String hashPrecedent, String hash) {

    /** Empreinte précédente de la toute première ligne. */
    static final String HASH_INITIAL = "0".repeat(64);

    static EvenementAudit suivant(long numero, Instant horodatage, String acteur, ActionAudit action, String ressource,
                                  ResultatAudit resultat, String details, String hashPrecedent) {
        // PostgreSQL garde les microsecondes : sans troncature, l'empreinte recalculée serait différente
        EvenementAudit sansHash = new EvenementAudit(numero, horodatage.truncatedTo(ChronoUnit.MICROS), acteur,
                action.name(), ressource, resultat.name(), details, hashPrecedent, null);
        return new EvenementAudit(numero, sansHash.horodatage, acteur, sansHash.action, ressource, sansHash.resultat,
                details, hashPrecedent, sansHash.calculerHash());
    }

    /** SHA-256(empreinte précédente + champs). */
    String calculerHash() {
        StringBuilder texte = new StringBuilder(hashPrecedent);
        ajouter(texte, Long.toString(numero));
        ajouter(texte, horodatage.toString());
        ajouter(texte, acteur);
        ajouter(texte, action);
        ajouter(texte, ressource);
        ajouter(texte, resultat);
        ajouter(texte, details);
        try {
            byte[] empreinte = MessageDigest.getInstance("SHA-256")
                    .digest(texte.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(empreinte);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 absent", e);
        }
    }

    /** Chaque champ est précédé de sa longueur : « ab » + « c » et « a » + « bc » donnent deux empreintes différentes. */
    private static void ajouter(StringBuilder texte, String champ) {
        texte.append('|').append(champ == null ? "absent" : champ.length() + ":" + champ);
    }
}
