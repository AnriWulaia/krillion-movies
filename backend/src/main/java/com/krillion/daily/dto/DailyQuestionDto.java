package com.krillion.daily.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * One question as the player sees it. There is deliberately no field for the valid answers.
 * Fields that do not apply to the current state are left out of the JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DailyQuestionDto(
        long id,
        int position,
        String text,
        String acceptedType,   // what the search box should offer: movie, tv or person
        State state,
        Integer points,        // SOLVED: points earned, EXPIRED: 0
        Instant deadlineAt,    // IN_PROGRESS only
        Integer bonusesUsed,   // IN_PROGRESS only
        Integer maxBonuses) {  // IN_PROGRESS only

    public enum State {
        NOT_STARTED,
        IN_PROGRESS,
        SOLVED,
        EXPIRED
    }
}
