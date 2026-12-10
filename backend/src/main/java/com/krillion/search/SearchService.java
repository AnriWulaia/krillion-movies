package com.krillion.search;

import com.krillion.common.BadRequestException;
import com.krillion.question.TmdbType;
import com.krillion.search.dto.SearchResult;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/** Checks the search input, then answers from the cache or asks TMDB. */
@Service
public class SearchService {

    static final int MAX_QUERY_LENGTH = 100;

    private final TmdbClient tmdb;
    private final SearchCache cache;

    public SearchService(TmdbClient tmdb, SearchCache cache) {
        this.tmdb = tmdb;
        this.cache = cache;
    }

    /**
     * @param rawQuery what the player typed
     * @param rawType  movie, tv or person; null or blank searches all three
     */
    public List<SearchResult> search(String rawQuery, String rawType) {
        String query = normalize(rawQuery);
        TmdbType type = parseType(rawType);

        // "Inception", "inception " and "INCEPTION" are the same search
        String key = (type == null ? "all" : type.value()) + ":" + query.toLowerCase(Locale.ROOT);
        List<SearchResult> cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        List<SearchResult> results = tmdb.search(type, query);
        cache.put(key, results);
        return results;
    }

    private static String normalize(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.strip().replaceAll("\\s+", " ");
        if (query.isEmpty()) {
            throw new BadRequestException("q is required");
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new BadRequestException("q must be at most " + MAX_QUERY_LENGTH + " characters");
        }
        return query;
    }

    private static TmdbType parseType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return null;
        }
        try {
            return TmdbType.fromValue(rawType.strip());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("type must be movie, tv or person");
        }
    }
}
