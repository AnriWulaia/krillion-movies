package com.krillion.search.dto;

/**
 * One autocomplete suggestion. The frontend sends (mediaType, tmdbId) back as the guess.
 *
 * @param year       release year (movie), first air year (tv), null for people or when unknown
 * @param imageUrl   poster (movie, tv) or profile photo (person), null when TMDB has none
 * @param department what a person is known for ("Acting", "Directing", ...), null for movies and shows
 */
public record SearchResult(
        String mediaType,
        long tmdbId,
        String title,
        Integer year,
        String imageUrl,
        String department) {
}
