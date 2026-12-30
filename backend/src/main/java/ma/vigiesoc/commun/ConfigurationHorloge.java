package ma.vigiesoc.commun;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** L'horloge est injectée partout : les tests peuvent ainsi avancer le temps. */
@Configuration
class ConfigurationHorloge {

    @Bean
    @Profile("!demo")
    Clock horloge() {
        return Clock.system(ZoneId.of("Africa/Casablanca"));
    }
}
