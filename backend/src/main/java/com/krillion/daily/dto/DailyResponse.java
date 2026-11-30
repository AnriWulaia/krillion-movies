package com.krillion.daily.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Today's questions with the caller's state for each.
 * serverTime lets the browser correct for a wrong clock when it draws the countdown.
 */
public record DailyResponse(LocalDate date, Instant serverTime, List<DailyQuestionDto> questions) {
}
