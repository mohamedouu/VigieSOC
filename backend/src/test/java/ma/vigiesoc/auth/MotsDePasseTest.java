package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ma.vigiesoc.commun.DonneeInvalideException;

/** ES-01 : Argon2id et politique des mots de passe. */
class MotsDePasseTest {

    private final MotsDePasse motsDePasse = new MotsDePasse();

    @Test
    void hachage_argon2id_avecLesParametresMinimaux() {
        String hache = motsDePasse.hacher("une phrase de passe");
        assertThat(hache).startsWith("$argon2id$v=19$m=19456,t=2,p=1$");
        assertThat(motsDePasse.verifier("une phrase de passe", hache)).isTrue();
        assertThat(motsDePasse.verifier("une autre phrase", hache)).isFalse();
        assertThat(motsDePasse.hacher("une phrase de passe")).isNotEqualTo(hache); // sel aléatoire
    }

    @Test
    void compteInexistant_calculFait_maisToujoursFaux() {
        assertThat(motsDePasse.verifier("n'importe quoi", null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"onze caract", "motdepasse2026", "MotDePasse2026", "jean.dupont-soc", "Jean.Dupont-SOC"})
    void motDePasseFaible_refuse(String motDePasse) {
        assertThatThrownBy(() -> motsDePasse.exigerRobuste(motDePasse, "jean.dupont-soc"))
                .isInstanceOf(DonneeInvalideException.class);
    }

    @Test
    void longueurs_limites() {
        assertThatCode(() -> motsDePasse.exigerRobuste("x".repeat(6) + "y".repeat(6), "a")).doesNotThrowAnyException();
        assertThatCode(() -> motsDePasse.exigerRobuste("z".repeat(128), "a")).doesNotThrowAnyException();
        assertThatThrownBy(() -> motsDePasse.exigerRobuste("z".repeat(129), "a"))
                .isInstanceOf(DonneeInvalideException.class);
    }

    @Test
    void motDePasseTemporaire_estRobusteEtDifferentAChaqueFois() {
        String premier = motsDePasse.genererTemporaire();
        assertThat(premier).hasSize(16).isNotEqualTo(motsDePasse.genererTemporaire());
        assertThatCode(() -> motsDePasse.exigerRobuste(premier, "a")).doesNotThrowAnyException();
    }
}
