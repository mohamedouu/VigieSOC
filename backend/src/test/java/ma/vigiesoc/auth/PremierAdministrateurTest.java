package ma.vigiesoc.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionOperations;

import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.commun.DemarrageRefuseException;
import ma.vigiesoc.utilisateur.Role;
import ma.vigiesoc.utilisateur.RoleRepository;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** ES-19 : pas de compte par défaut ; le premier administrateur vient des variables choisies par l'installateur. */
class PremierAdministrateurTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);

    @ParameterizedTest
    @CsvSource({
            "'', une phrase de passe, VIGIESOC_ADMIN_IDENTIFIANT est absente",
            "chef, '', VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL est absente",
            "chef, court, est trop faible",
            "chef, motdepasse2026, est trop faible",
            "un espace, une phrase de passe, identifiant valable"})
    void variableAbsenteOuFaible_demarrageRefuse(String identifiant, String motDePasse, String message) {
        assertThatThrownBy(() -> demarrer(identifiant, motDePasse))
                .isInstanceOf(DemarrageRefuseException.class).hasMessageContaining(message);
        verify(utilisateurs, never()).save(any());
    }

    @Test
    void baseVide_administrateurCree_avecUnMotDePasseTemporaire() {
        when(roles.findById("ADMINISTRATEUR")).thenReturn(Optional.of(mock(Role.class)));
        demarrer("Chef.Admin", "une phrase de passe");

        ArgumentCaptor<Utilisateur> cree = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurs).save(cree.capture());
        assertThat(cree.getValue().getIdentifiant()).isEqualTo("chef.admin");
        assertThat(cree.getValue().isMotDePasseTemporaire()).isTrue();
    }

    @Test
    void compteDejaPresent_rienNEstCree() {
        when(utilisateurs.count()).thenReturn(1L);
        demarrer("", "");
        verify(utilisateurs, never()).save(any());
    }

    private void demarrer(String identifiant, String motDePasse) {
        MockEnvironment environnement = new MockEnvironment()
                .withProperty("VIGIESOC_ADMIN_IDENTIFIANT", identifiant)
                .withProperty("VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL", motDePasse);
        new PremierAdministrateur(utilisateurs, roles, new MotsDePasse(), mock(JournalAudit.class),
                TransactionOperations.withoutTransaction(), environnement, Clock.systemUTC())
                .afterSingletonsInstantiated();
    }
}
