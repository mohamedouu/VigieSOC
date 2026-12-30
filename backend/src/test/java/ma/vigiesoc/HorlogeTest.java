package ma.vigiesoc;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Horloge réelle que les tests peuvent avancer, pour vérifier les délais sans attendre. */
public class HorlogeTest extends Clock {

    private volatile Duration decalage = Duration.ZERO;
    private volatile Instant fige;

    /** Arrête le temps : un test ne dépend plus du moment exact où il s'exécute. */
    public void figer() {
        fige = Instant.now();
    }

    public void avancer(Duration duree) {
        decalage = decalage.plus(duree);
    }

    public void remettreALHeure() {
        decalage = Duration.ZERO;
        fige = null;
    }

    @Override
    public Instant instant() {
        return (fige == null ? Instant.now() : fige).plus(decalage);
    }

    @Override
    public ZoneId getZone() {
        return ZoneId.of("Africa/Casablanca");
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }

    @TestConfiguration
    static class Configuration {

        @Bean
        @Primary
        HorlogeTest horlogeTest() {
            return new HorlogeTest();
        }
    }
}
