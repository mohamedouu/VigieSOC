package ma.vigiesoc.acces;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import ma.vigiesoc.TestIntegration;

/** ES-05, ES-18 : les permissions en base sont exactement le tableau de securite/CONTROLE-ACCES.md, § 2. */
class MatriceRbacTest extends TestIntegration {

    private static final List<String> ROLES =
            List.of("DECLARANT", "ANALYSTE", "RESPONSABLE", "ADMINISTRATEUR", "AUDITEUR");

    /** Une ligne par permission, une colonne par rôle dans l'ordre de ROLES. */
    private static final String TABLEAU = """
            INCIDENT_CREATE          | X | X | X | - | -
            INCIDENT_READ            | X | X | X | - | -
            COMMENT_CREATE           | X | X | X | - | -
            MODIFICATION_REQUEST     | X | X | X | - | -
            INCIDENT_QUALIFY         | - | X | X | - | -
            MODIFICATION_DECIDE      | - | X | X | - | -
            INCIDENT_START           | - | X | - | - | -
            INCIDENT_RESOLVE         | - | X | - | - | -
            INCIDENT_ESCALATE        | - | X | - | - | -
            INCIDENT_ASSIGN          | - | - | X | - | -
            INCIDENT_REJECT          | - | - | X | - | -
            INCIDENT_CLOSE           | - | - | X | - | -
            INCIDENT_CLASSIFY_SECRET | - | - | X | - | -
            USER_MANAGE              | - | - | - | X | -
            AUDIT_READ               | - | - | - | - | X
            AUDIT_VERIFY             | - | - | - | - | X
            """;

    static Stream<Arguments> cases() {
        return TABLEAU.lines().flatMap(ligne -> {
            String[] colonnes = Arrays.stream(ligne.split("\\|")).map(String::strip).toArray(String[]::new);
            return IntStream.range(0, ROLES.size())
                    .mapToObj(i -> Arguments.of(ROLES.get(i), colonnes[0], colonnes[i + 1].equals("X")));
        });
    }

    @ParameterizedTest(name = "{0} / {1} : {2}")
    @MethodSource("cases")
    void permission(String role, String permission, boolean attendue) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app.role_permission WHERE role_code = ? "
                + "AND permission_code = ?", Long.class, role, permission)).isEqualTo(attendue ? 1 : 0);
    }

    @Test
    void aucunePermissionNiRoleEnPlus() {
        assertThat(jdbc.queryForList("SELECT code FROM app.permission", String.class))
                .containsExactlyInAnyOrder(TABLEAU.lines().map(l -> l.split("\\|")[0].strip()).toArray(String[]::new));
        assertThat(jdbc.queryForList("SELECT DISTINCT role_code FROM app.role_permission", String.class))
                .containsExactlyInAnyOrderElementsOf(ROLES);
    }
}
