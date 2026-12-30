package ma.vigiesoc.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

/** ES-10 : AES-256-GCM. */
class ChiffreurChampsTest {

    private final ChiffreurChamps chiffreur = new ChiffreurChamps(cle((byte) 1));

    @Test
    void dechiffrer_redonneLeTexte_avecAccentsEtTexteVide() {
        assertThat(chiffreur.dechiffrer(chiffreur.chiffrer("Fuite présumée : 2,3 Go"))).isEqualTo("Fuite présumée : 2,3 Go");
        assertThat(chiffreur.dechiffrer(chiffreur.chiffrer(""))).isEmpty();
    }

    @Test
    void deuxChiffrements_duMemeTexte_sontDifferents() {
        assertThat(chiffreur.chiffrer("même texte")).isNotEqualTo(chiffreur.chiffrer("même texte"));
    }

    @Test
    void texteChiffreModifie_estRefuse() {
        byte[] octets = Base64.getDecoder().decode(chiffreur.chiffrer("description"));
        for (int position : new int[] {0, 12, octets.length - 1}) { // IV, texte chiffré, étiquette
            byte[] modifie = octets.clone();
            modifie[position] ^= 1;
            assertThatThrownBy(() -> chiffreur.dechiffrer(Base64.getEncoder().encodeToString(modifie)))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("Déchiffrement refusé");
        }
    }

    @Test
    void autreCle_neDechiffrePas() {
        String chiffre = chiffreur.chiffrer("secret");
        assertThatThrownBy(() -> new ChiffreurChamps(cle((byte) 2)).dechiffrer(chiffre))
                .isInstanceOf(IllegalStateException.class);
    }

    private static String cle(byte octet) {
        byte[] octets = new byte[32];
        java.util.Arrays.fill(octets, octet);
        return Base64.getEncoder().encodeToString(octets);
    }
}
