package ma.vigiesoc.demo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Horloge réglable pendant le chargement des données de démonstration ; elle suit ensuite l'heure réelle. */
@Component
@Profile("demo")
class HorlogeDemo extends Clock {

    static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");

    private volatile Instant reglage;

    void regler(Instant instant) {
        reglage = instant;
    }

    void remettreALHeure() {
        reglage = null;
    }

    @Override
    public Instant instant() {
        return reglage == null ? Instant.now() : reglage;
    }

    @Override
    public ZoneId getZone() {
        return ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }
}
