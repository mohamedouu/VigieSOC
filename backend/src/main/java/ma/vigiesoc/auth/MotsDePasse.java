package ma.vigiesoc.auth;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import ma.vigiesoc.commun.DonneeInvalideException;

/** Hachage Argon2id et politique des mots de passe (ES-01). */
@Component
public class MotsDePasse {

    public static final int LONGUEUR_MIN = 12;
    public static final int LONGUEUR_MAX = 128;

    /** Sans caractères faciles à confondre (0 et O, 1, l et I). */
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int LONGUEUR_TEMPORAIRE = 16;

    /** Argon2id : 19 Mio de mémoire, 2 itérations, parallélisme 1 (recommandation OWASP). */
    private final PasswordEncoder argon2 = new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    private final SecureRandom aleatoire = new SecureRandom();
    private final Set<String> courants = lireMotsDePasseCourants();
    private final String hacheFactice = argon2.encode(genererTemporaire());

    public String hacher(String motDePasse) {
        return argon2.encode(motDePasse);
    }

    /**
     * Si le compte n'existe pas (hache null), un calcul factice donne la même durée de réponse : on ne peut pas
     * deviner quels comptes existent.
     */
    public boolean verifier(String motDePasse, String hache) {
        boolean correspond = argon2.matches(motDePasse, hache == null ? hacheFactice : hache);
        return hache != null && correspond;
    }

    /** Longueur et mots de passe courants ; pas de règle de composition. */
    public void exigerRobuste(String motDePasse, String identifiant) {
        int longueur = motDePasse.codePointCount(0, motDePasse.length());
        if (longueur < LONGUEUR_MIN || longueur > LONGUEUR_MAX) {
            throw new DonneeInvalideException("Le mot de passe doit contenir entre " + LONGUEUR_MIN + " et "
                    + LONGUEUR_MAX + " caractères.");
        }
        if (motDePasse.equalsIgnoreCase(identifiant)) {
            throw new DonneeInvalideException("Le mot de passe doit être différent de l'identifiant.");
        }
        if (courants.contains(motDePasse.toLowerCase(Locale.ROOT))) {
            throw new DonneeInvalideException("Ce mot de passe est trop courant. Choisissez-en un autre.");
        }
    }

    public String genererTemporaire() {
        return aleatoire.ints(LONGUEUR_TEMPORAIRE, 0, ALPHABET.length())
                .mapToObj(i -> String.valueOf(ALPHABET.charAt(i))).collect(Collectors.joining());
    }

    private static Set<String> lireMotsDePasseCourants() {
        try {
            return new ClassPathResource("mots-de-passe-courants.txt").getContentAsString(StandardCharsets.UTF_8)
                    .lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#"))
                    .collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
