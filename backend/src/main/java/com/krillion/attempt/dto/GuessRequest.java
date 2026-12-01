package com.krillion.attempt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** A guess is a TMDB entity picked from the search box, never free text. */
public record GuessRequest(
        @NotBlank String mediaType,   // movie, tv or person
        @NotNull @Positive Long tmdbId) {
}
