package ma.vigiesoc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** L'utilisateur par défaut de Spring Security est désactivé : aucun compte par défaut (ES-19). */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class VigieSocApplication {

    public static void main(String[] args) {
        SpringApplication.run(VigieSocApplication.class, args);
    }
}
