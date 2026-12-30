package ma.vigiesoc.commun;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.builder.SpringApplicationBuilder;

import ma.vigiesoc.VigieSocApplication;

/** ES-11 : sans secret valable, l'application ne démarre pas (vérifié avant toute connexion à la base). */
class DemarrageRefuseTest {

    private static final String CLE_VALABLE = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";

    @Test
    void sansCleDeChiffrement() {
        refuse(Map.of("VIGIESOC_CLE_CHIFFREMENT", ""), "la variable VIGIESOC_CLE_CHIFFREMENT est absente");
    }

    /** Le profil de démonstration n'a pas de mot de passe par défaut (ES-19). */
    @Test
    void demonstrationSansMotDePasse() {
        refuse(Map.of("VIGIESOC_DEMO_MOT_DE_PASSE", "", "spring.profiles.active", "demo"),
                "la variable VIGIESOC_DEMO_MOT_DE_PASSE est absente");
    }

    @ParameterizedTest
    @CsvSource({
            "VIGIESOC_CLE_CHIFFREMENT, A_REMPLACER, n'est pas une valeur Base64",
            "VIGIESOC_CLE_CHIFFREMENT, dHJvcCBjb3VydA==, exactement 32 octets",
            "VIGIESOC_DB_APP_MOT_DE_PASSE, A_REMPLACER, au moins 16 caractères",
            "VIGIESOC_DB_MIGRATION_MOT_DE_PASSE, court, au moins 16 caractères"})
    void secretTropFaible(String variable, String valeur, String message) {
        refuse(Map.of(variable, valeur), message);
    }

    private void refuse(Map<String, String> changement, String message) {
        List<String> arguments = new ArrayList<>(List.of("--server.port=0",
                "--VIGIESOC_DB_APP_MOT_DE_PASSE=valeur-de-test-assez-longue",
                "--VIGIESOC_DB_MIGRATION_MOT_DE_PASSE=valeur-de-test-assez-longue",
                "--VIGIESOC_CLE_CHIFFREMENT=" + CLE_VALABLE));
        changement.forEach((variable, valeur) -> {
            arguments.removeIf(a -> a.startsWith("--" + variable + "="));
            arguments.add("--" + variable + "=" + valeur);
        });
        assertThatThrownBy(() -> new SpringApplicationBuilder(VigieSocApplication.class)
                .run(arguments.toArray(String[]::new)))
                .isInstanceOf(DemarrageRefuseException.class)
                .hasMessageContaining(message);
    }
}
