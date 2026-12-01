package com.krillion.attempt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.krillion.attempt.QuestionAttempt;

import java.time.Instant;

/**
 * The answer to a guess. Which fields are present depends on the result:
 *  CORRECT          points, sharePercent
 *  WRONG            serverTime, deadlineAt, bonusesUsed, maxBonuses (the new deadline)
 *  DUPLICATE_GUESS  serverTime, deadlineAt, bonusesUsed, maxBonuses (nothing changed)
 *  EXPIRED          nothing else
 *  ALREADY_SOLVED   points
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GuessResponse(
        Result result,
        Integer points,
        Double sharePercent,
        Instant serverTime,
        Instant deadlineAt,
        Integer bonusesUsed,
        Integer maxBonuses) {

    public enum Result {
        CORRECT,
        WRONG,
        DUPLICATE_GUESS,
        EXPIRED,
        ALREADY_SOLVED
    }

    public static GuessResponse correct(int points, double sharePercent) {
        return new GuessResponse(Result.CORRECT, points, sharePercent, null, null, null, null);
    }

    public static GuessResponse wrong(Instant now, QuestionAttempt attempt, int maxBonuses) {
        return new GuessResponse(Result.WRONG, null, null, now,
                attempt.getDeadlineAt(), attempt.getBonusesUsed(), maxBonuses);
    }

    public static GuessResponse duplicate(Instant now, QuestionAttempt attempt, int maxBonuses) {
        return new GuessResponse(Result.DUPLICATE_GUESS, null, null, now,
                attempt.getDeadlineAt(), attempt.getBonusesUsed(), maxBonuses);
    }

    public static GuessResponse expired() {
        return new GuessResponse(Result.EXPIRED, null, null, null, null, null, null);
    }

    public static GuessResponse alreadySolved(int points) {
        return new GuessResponse(Result.ALREADY_SOLVED, points, null, null, null, null, null);
    }
}
