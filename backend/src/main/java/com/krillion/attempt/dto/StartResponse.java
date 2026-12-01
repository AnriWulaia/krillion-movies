package com.krillion.attempt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.krillion.attempt.AttemptStatus;
import com.krillion.attempt.QuestionAttempt;

import java.time.Instant;

/** The state of a question after it was started (or looked up again). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StartResponse(
        AttemptStatus state,
        Instant serverTime,
        Instant deadlineAt,     // IN_PROGRESS only
        Integer bonusesUsed,    // IN_PROGRESS only
        Integer maxBonuses,     // IN_PROGRESS only
        Integer points) {       // SOLVED: points earned, EXPIRED: 0

    public static StartResponse of(QuestionAttempt attempt, Instant now, int maxBonuses) {
        return switch (attempt.getStatus()) {
            case IN_PROGRESS -> new StartResponse(AttemptStatus.IN_PROGRESS, now,
                    attempt.getDeadlineAt(), attempt.getBonusesUsed(), maxBonuses, null);
            case SOLVED -> new StartResponse(AttemptStatus.SOLVED, now,
                    null, null, null, attempt.getPoints());
            case EXPIRED -> new StartResponse(AttemptStatus.EXPIRED, now,
                    null, null, null, 0);
        };
    }
}
