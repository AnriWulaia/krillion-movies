package com.krillion.daily;

import java.time.LocalDate;

/**
 * Something that can fill a day with questions. Today that is the dev seeder; later the TMDB
 * question generator. The scheduler calls it ahead of time so a day never starts without a set.
 */
public interface DailySetCreator {

    /** Creates the daily set for that date. Does nothing if it already exists. */
    void createFor(LocalDate date);
}
