package ma.vigiesoc.commun;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Chiffrement au repos des champs sensibles (ES-10) : AES-256-GCM.
 * Format enregistré : Base64(IV de 12 octets + texte chiffré + étiquette d'authentification de 16 octets).
 */
@Component
public class ChiffreurChamps {

    private static final String ALGORITHME = "AES/GCM/NoPadding";
    private static final int TAILLE_IV = 12;
    private static final int BITS_ETIQUETTE = 128;

    private final SecretKey cle;
    private final SecureRandom aleatoire = new SecureRandom();

    ChiffreurChamps(@Value("${VIGIESOC_CLE_CHIFFREMENT}") String cleBase64) {
        this.cle = new SecretKeySpec(Base64.getDecoder().decode(cleBase64.strip()), "AES");
    }

    public String chiffrer(String clair) {
        try {
            // Un IV ne doit jamais servir deux fois avec la même clé : il est tiré au hasard à chaque appel
            byte[] iv = new byte[TAILLE_IV];
            aleatoire.nextBytes(iv);
            byte[] chiffre = initialiser(Cipher.ENCRYPT_MODE, iv).doFinal(clair.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder()
                    .encodeToString(ByteBuffer.allocate(iv.length + chiffre.length).put(iv).put(chiffre).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement impossible", e);
        }
    }

    public String dechiffrer(String enregistre) {
        try {
            byte[] octets = Base64.getDecoder().decode(enregistre);
            byte[] iv = new byte[TAILLE_IV];
            ByteBuffer tampon = ByteBuffer.wrap(octets).get(iv);
            byte[] chiffre = new byte[tampon.remaining()];
            tampon.get(chiffre);
            return new String(initialiser(Cipher.DECRYPT_MODE, iv).doFinal(chiffre), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | RuntimeException e) {
            // GCM vérifie l'intégrité : une valeur modifiée, ou une autre clé, donne une erreur
            throw new IllegalStateException("Déchiffrement refusé : valeur modifiée ou clé différente", e);
        }
    }

    private Cipher initialiser(int mode, byte[] iv) throws GeneralSecurityException {
        Cipher aes = Cipher.getInstance(ALGORITHME);
        aes.init(mode, cle, new GCMParameterSpec(BITS_ETIQUETTE, iv));
        return aes;
    }
}
