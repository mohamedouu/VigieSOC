package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** ES-02 : vecteurs officiels de la RFC 6238 (annexe B, SHA-1) et de la RFC 4648 (Base32). */
class TotpTest {

    private static final byte[] CLE_RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String SECRET = Totp.enBase32(CLE_RFC);
    private static final Instant T = Instant.ofEpochSecond(1_111_111_111);

    @ParameterizedTest
    @CsvSource({"59, 94287082", "1111111109, 07081804", "1111111111, 14050471", "1234567890, 89005924",
            "2000000000, 69279037", "20000000000, 65353130"})
    void vecteursOfficiels(long secondes, String code8Chiffres) {
        long pas = Totp.pas(Instant.ofEpochSecond(secondes));
        assertThat("%08d".formatted(Totp.troncature(CLE_RFC, pas) % 100_000_000)).isEqualTo(code8Chiffres);
        assertThat(Totp.code(SECRET, pas)).isEqualTo(code8Chiffres.substring(2));
    }

    @ParameterizedTest
    @CsvSource({"f, MY", "fo, MZXQ", "foo, MZXW6", "foob, MZXW6YQ", "fooba, MZXW6YTB", "foobar, MZXW6YTBOI"})
    void base32(String texte, String attendu) {
        byte[] octets = texte.getBytes(StandardCharsets.US_ASCII);
        assertThat(Totp.enBase32(octets)).isEqualTo(attendu);
        assertThat(Totp.depuisBase32(attendu)).isEqualTo(octets);
    }

    @ParameterizedTest
    @CsvSource({"-2, false", "-1, true", "0, true", "1, true", "2, false"})
    void fenetreDe30Secondes(int decalage, boolean accepte) {
        String code = Totp.code(SECRET, Totp.pas(T) + decalage);
        assertThat(Totp.verifier(SECRET, code, T, null).isPresent()).isEqualTo(accepte);
    }

    @Test
    void codeDejaUtilise_ouPlusAncien_refuse() {
        long pas = Totp.pas(T);
        assertThat(Totp.verifier(SECRET, Totp.code(SECRET, pas), T, null)).hasValue(pas);
        assertThat(Totp.verifier(SECRET, Totp.code(SECRET, pas), T, pas)).isEmpty();
        assertThat(Totp.verifier(SECRET, Totp.code(SECRET, pas - 1), T, pas)).isEmpty();
        assertThat(Totp.verifier(SECRET, Totp.code(SECRET, pas + 1), T, pas)).hasValue(pas + 1);
    }

    @Test
    void secret_de20Octets_differentAChaqueFois() {
        String secret = Totp.genererSecret();
        assertThat(Totp.depuisBase32(secret)).hasSize(20);
        assertThat(secret).matches("[A-Z2-7]{32}").isNotEqualTo(Totp.genererSecret());
    }
}
