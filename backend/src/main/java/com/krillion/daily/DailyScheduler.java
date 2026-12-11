package com.krillion.daily;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Housekeeping that runs every few minutes (krillion.schedule.interval, default 5 min):
 *  - finalizes every finished day that is still ACTIVE
 *  - makes sure today and tomorrow have a daily set, so a day never starts empty
 *
 * Running it often is harmless: every step does nothing when there is nothing to do.
 * Switched off with krillion.schedule.enabled=false (the integration tests do that).
 */
@Component
@ConditionalOnProperty(name = "krillion.schedule.enabled", havingValue = "true", matchIfMissing = true)
public class DailyScheduler {

    private static final Logger log = LoggerFactory.getLogger(DailyScheduler.class);

    private final GameDay gameDay;
    private final DailySetRepository dailySets;
    private final DailyFinalizer finalizer;
    private final Optional<DailySetCreator> creator;

    public DailyScheduler(GameDay gameDay, DailySetRepository dailySets, DailyFinalizer finalizer,
                          Optional<DailySetCreator> creator) {
        this.gameDay = gameDay;
        this.dailySets = dailySets;
        this.finalizer = finalizer;
        this.creator = creator;
        if (creator.isEmpty()) {
            log.warn("No DailySetCreator: new days will have no questions (turn on krillion.dev-seed)");
        }
    }

    @Scheduled(initialDelayString = "${krillion.schedule.initial-delay:PT5S}",
            fixedDelayString = "${krillion.schedule.interval:PT5M}")
    public void run() {
        finalizeFinishedDays();
        ensureSets();
    }

    void finalizeFinishedDays() {
        LocalDate today = gameDay.today();
        for (DailySet set : dailySets.findByStatusAndPlayDateBeforeOrderByPlayDateAsc(DailySetStatus.ACTIVE, today)) {
            try {
                DailyFinalizer.Outcome outcome = finalizer.finalizeSet(set.getId());
                if (outcome == DailyFinalizer.Outcome.STILL_RUNNING) {
                    log.info("The day {} still has a running question; finalizing later", set.getPlayDate());
                }
            } catch (RuntimeException e) {
                // one broken day must not stop the others or the set creation below
                log.error("Could not finalize the day {}", set.getPlayDate(), e);
            }
        }
    }

    void ensureSets() {
        if (creator.isEmpty()) {
            return;
        }
        LocalDate today = gameDay.today();
        for (LocalDate date : new LocalDate[] {today, today.plusDays(1)}) {
            if (dailySets.findByPlayDate(date).isPresent()) {
                continue;
            }
            try {
                creator.get().createFor(date);
            } catch (DataIntegrityViolationException e) {
                // another instance created it at the same moment: that is fine
                log.info("The daily set for {} was created elsewhere", date);
            } catch (RuntimeException e) {
                log.error("Could not create the daily set for {}", date, e);
            }
        }
    }
}
