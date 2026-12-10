package com.krillion.search;

import com.krillion.common.BadRequestException;
import com.krillion.question.TmdbType;
import com.krillion.search.dto.SearchResult;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchServiceTest {

    /** Records every call instead of going to TMDB. */
    static class FakeTmdb extends TmdbClient {
        final List<String> calls = new ArrayList<>();

        FakeTmdb() {
            super(new TmdbProperties("key", "http://unused", "http://unused", "en-US",
                    Duration.ofSeconds(1), Duration.ofSeconds(1), 10, Duration.ofMinutes(10), 100),
                    RestClient.builder());
        }

        @Override
        public List<SearchResult> search(TmdbType type, String query) {
            calls.add((type == null ? "all" : type.value()) + "|" + query);
            return List.of(new SearchResult("movie", 1, query, null, null, null));
        }
    }

    /** A clock the test can move forward. */
    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-10T12:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final FakeTmdb tmdb = new FakeTmdb();
    private final MutableClock clock = new MutableClock();
    private final SearchService service =
            new SearchService(tmdb, new SearchCache(Duration.ofMinutes(10), 100, clock), null, "tmdb");

    @Test
    void trimsAndCollapsesSpaces() {
        service.search("  the   dark knight ", "movie");
        assertThat(tmdb.calls).containsExactly("movie|the dark knight");
    }

    @Test
    void sameSearchInAnotherCaseComesFromTheCache() {
        service.search("Inception", "movie");
        service.search("inception ", "MOVIE");
        assertThat(tmdb.calls).hasSize(1);
    }

    @Test
    void differentTypesAreCachedSeparately() {
        service.search("alien", "movie");
        service.search("alien", "tv");
        service.search("alien", null);
        assertThat(tmdb.calls).containsExactly("movie|alien", "tv|alien", "all|alien");
    }

    @Test
    void cacheEntriesExpire() {
        service.search("alien", "movie");
        clock.now = clock.now.plus(Duration.ofMinutes(11));
        service.search("alien", "movie");
        assertThat(tmdb.calls).hasSize(2);
    }

    @Test
    void blankTypeMeansAllTypes() {
        service.search("alien", " ");
        assertThat(tmdb.calls).containsExactly("all|alien");
    }

    @Test
    void rejectsMissingOrBlankQuery() {
        assertThatThrownBy(() -> service.search(null, "movie")).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search("   ", "movie")).isInstanceOf(BadRequestException.class);
        assertThat(tmdb.calls).isEmpty();
    }

    @Test
    void rejectsTooLongQuery() {
        assertThatThrownBy(() -> service.search("x".repeat(SearchService.MAX_QUERY_LENGTH + 1), null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsUnknownType() {
        assertThatThrownBy(() -> service.search("alien", "game"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("movie, tv or person");
    }

    @Test
    void rejectsUnknownSource() {
        assertThatThrownBy(() -> new SearchService(tmdb, null, null, "google"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cacheDropsTheLeastRecentlyUsedEntryWhenFull() {
        SearchCache cache = new SearchCache(Duration.ofMinutes(10), 2, clock);
        cache.put("a", List.of());
        cache.put("b", List.of());
        cache.get("a");            // a is now more recent than b
        cache.put("c", List.of());
        assertThat(cache.get("a")).isNotNull();
        assertThat(cache.get("b")).isNull();
        assertThat(cache.size()).isEqualTo(2);
    }
}
