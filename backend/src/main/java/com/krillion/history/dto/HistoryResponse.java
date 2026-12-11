package com.krillion.history.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;

/** A logged-in player's results: lifetime totals plus the most recent days. */
public record HistoryResponse(Summary summary, List<Day> days) {

    /** Over every day ever played, not only the days listed. */
    public record Summary(int daysPlayed, long totalPoints, int solved, int answered,
                          double averagePerDay, BestDay bestDay) {
    }

    public record BestDay(LocalDate date, long points) {
    }

    /**
     * One day. finalized = the points will not change any more. Only the questions this
     * player started are listed; questionCount is how many the day had.
     */
    public record Day(LocalDate date, boolean finalized, long points, int solved, int questionCount,
                      List<Item> questions) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(int position, String text, String acceptedType, String state, int points, Answer answer) {
    }

    /** What the player answered with, for solved questions. */
    public record Answer(String mediaType, long tmdbId, String title) {
    }
}
