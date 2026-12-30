package ma.vigiesoc.auth;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.OptionalLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Codes à usage unique basés sur le temps, RFC 6238 : HMAC-SHA1, 6 chiffres, un nouveau code toutes les 30 s (ES-02). */
final class Totp {

    private static final int DUREE_PAS = 30;
    private static final int OCTETS_SECRET = 20;
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom ALEA = new SecureRandom();

    private Totp() {
    }

    static String genererSecret() {
        byte[] secret = new byte[OCTETS_SECRET];
        ALEA.nextBytes(secret);
        return enBase32(secret);
    }

    /** Adresse lue par l'application d'authentification (QR code). L'identifiant n'a que des caractères simples. */
    static String uri(String identifiant, String secret) {
        return "otpauth://totp/VigieSOC:" + identifiant + "?secret=" + secret + "&issuer=VigieSOC";
    }

    /**
     * Accepte le code du moment, le précédent et le suivant (± 30 s), mais jamais un code déjà utilisé ni plus ancien.
     * Renvoie l'intervalle de temps du code accepté, à garder comme « dernier utilisé ».
     */
    static OptionalLong verifier(String secret, String code, Instant maintenant, Long dernierPas) {
        long pasActuel = pas(maintenant);
        OptionalLong trouve = OptionalLong.empty();
        for (long pas = pasActuel - 1; pas <= pasActuel + 1; pas++) {
            boolean egal = MessageDigest.isEqual( // comparaison en temps constant
                    code(secret, pas).getBytes(StandardCharsets.US_ASCII), code.getBytes(StandardCharsets.US_ASCII));
            if (egal && (dernierPas == null || pas > dernierPas)) {
                trouve = OptionalLong.of(pas);
            }
        }
        return trouve;
    }

    static long pas(Instant instant) {
        return Math.floorDiv(instant.getEpochSecond(), DUREE_PAS);
    }

    static String code(String secret, long pas) {
        return "%06d".formatted(troncature(depuisBase32(secret), pas) % 1_000_000);
    }

    /** Troncature dynamique de la RFC 4226, § 5.3. */
    static int troncature(byte[] cle, long pas) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA1");
            hmac.init(new SecretKeySpec(cle, "HmacSHA1"));
            byte[] empreinte = hmac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(pas).array());
            int position = empreinte[empreinte.length - 1] & 0x0F;
            return ByteBuffer.wrap(empreinte).getInt(position) & 0x7FFF_FFFF;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static String enBase32(byte[] octets) {
        StringBuilder texte = new StringBuilder();
        int reste = 0;
        int bits = 0;
        for (byte octet : octets) {
            reste = (reste << 8) | (octet & 0xFF);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                texte.append(BASE32.charAt((reste >> bits) & 0x1F));
            }
        }
        if (bits > 0) {
            texte.append(BASE32.charAt((reste << (5 - bits)) & 0x1F));
        }
        return texte.toString();
    }

    static byte[] depuisBase32(String texte) {
        ByteBuffer octets = ByteBuffer.allocate(texte.length() * 5 / 8);
        int reste = 0;
        int bits = 0;
        for (char lettre : texte.toCharArray()) {
            reste = (reste << 5) | BASE32.indexOf(lettre);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                octets.put((byte) (reste >> bits));
            }
        }
        return octets.array();
    }
}
