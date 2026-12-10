package com.krillion.search;

import com.krillion.search.dto.SearchResult;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small in-memory cache for search results: entries live for a fixed time and the least
 * recently used one is dropped when the cache is full. Players type the same prefixes all
 * day ("inc", "ince", ...), so this saves most TMDB calls.
 */
public class SearchCache {

    private record Cached(List<SearchResult> results, Instant expiresAt) {
    }

    private final Duration ttl;
    private final Clock clock;
    private final Map<String, Cached> entries;

    public SearchCache(Duration ttl, int maxEntries, Clock clock) {
        this.ttl = ttl;
        this.clock = clock;
        // access order = true makes this an LRU map
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest) {
                return size() > maxEntries;
            }
        };
    }

    /** @return the cached results, or null when there is nothing fresh for this key */
    public synchronized List<SearchResult> get(String key) {
        Cached entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        if (!clock.instant().isBefore(entry.expiresAt())) {
            entries.remove(key);
            return null;
        }
        return entry.results();
    }

    public synchronized void put(String key, List<SearchResult> results) {
        entries.put(key, new Cached(List.copyOf(results), clock.instant().plus(ttl)));
    }

    public synchronized int size() {
        return entries.size();
    }
}
