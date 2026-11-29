package com.krillion.daily;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Decides what "today" means for the game. A new daily set starts when the date changes
 * in this time zone.
 */
@Component
public class GameDay {

    private final Clock clock;
    private final ZoneId zone;

    public GameDay(Clock clock, @Value("${krillion.timezone:UTC}") String zone) {
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    public ZoneId zone() {
        return zone;
    }
}
