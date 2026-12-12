package com.krillion.generation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.krillion.search.TmdbProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Reads TMDB for the question generator. Calls are spaced out a little and a 429 is retried after
 * the wait TMDB asks for, because building one day can take a few hundred calls.
 */
public class TmdbCatalogClient implements TmdbCatalog {

    private static final Logger log = LoggerFactory.getLogger(TmdbCatalogClient.class);
    private static final int MAX_TRIES = 4;

    private final TmdbProperties props;
    private final RestClient http;
    private final Duration spacing;
    private long lastCallNanos;

    public TmdbCatalogClient(TmdbProperties props, RestClient.Builder builder, Duration spacing) {
        this.props = props;
        this.spacing = spacing;
        builder.baseUrl(props.baseUrl());
        if (props.isBearerToken()) {
            builder.defaultHeader("Authorization", "Bearer " + props.apiKey());
        }
        this.http = builder.build();
    }

    // ---- the catalogue -----------------------------------------------------------------

    @Override
    public Page discoverMovies(Map<String, String> params, int page) {
        return discover("/discover/movie", params, page);
    }

    @Override
    public Page discoverTv(Map<String, String> params, int page) {
        return discover("/discover/tv", params, page);
    }

    private Page discover(String path, Map<String, String> params, int page) {
        JsonPage body = get(path, b -> {
            params.forEach(b::queryParam);
            b.queryParam("include_adult", "false");
            b.queryParam("page", page);
        }, JsonPage.class);
        if (body == null || body.results() == null) {
            return new Page(List.of(), 0, 0);
        }
        List<Title> titles = body.results().stream()
                .filter(item -> !Boolean.TRUE.equals(item.adult()))
                .map(item -> new Title(item.id(), firstNonBlank(item.title(), item.name()),
                        year(firstNonBlank(item.releaseDate(), item.firstAirDate())), pop(item.popularity())))
                .filter(t -> t.title() != null)
                .toList();
        return new Page(titles, body.totalPages() == null ? 1 : body.totalPages(),
                body.totalResults() == null ? titles.size() : body.totalResults());
    }

    @Override
    public List<CastMember> movieCast(long movieId) {
        return cast(get("/movie/" + movieId + "/credits", b -> { }, JsonCredits.class));
    }

    @Override
    public List<CastMember> tvCast(long tvId) {
        // aggregate_credits lists everyone who was in any season, not only the latest one
        return cast(get("/tv/" + tvId + "/aggregate_credits", b -> { }, JsonCredits.class));
    }

    private static List<CastMember> cast(JsonCredits credits) {
        if (credits == null || credits.cast() == null) {
            return List.of();
        }
        return credits.cast().stream()
                .filter(c -> !Boolean.TRUE.equals(c.adult()) && c.name() != null)
                .map(c -> new CastMember(c.id(), c.name(), pop(c.popularity()), c.order() == null ? 999 : c.order()))
                .sorted(Comparator.comparingInt(CastMember::order))
                .toList();
    }

    @Override
    public List<Named> movieDirectors(long movieId) {
        JsonCredits credits = get("/movie/" + movieId + "/credits", b -> { }, JsonCredits.class);
        if (credits == null || credits.crew() == null) {
            return List.of();
        }
        return credits.crew().stream()
                .filter(c -> "Director".equals(c.job()) && c.name() != null)
                .map(c -> new Named(c.id(), c.name()))
                .distinct()
                .toList();
    }

    @Override
    public List<Title> personMovieCast(long personId) {
        JsonPersonCredits credits = get("/person/" + personId + "/movie_credits", b -> { }, JsonPersonCredits.class);
        return credits == null ? List.of() : titles(credits.cast());
    }

    @Override
    public List<Title> personMoviesDirected(long personId) {
        JsonPersonCredits credits = get("/person/" + personId + "/movie_credits", b -> { }, JsonPersonCredits.class);
        if (credits == null || credits.crew() == null) {
            return List.of();
        }
        return titles(credits.crew().stream().filter(c -> "Director".equals(c.job())).toList());
    }

    @Override
    public List<Title> personTvCast(long personId) {
        JsonPersonCredits credits = get("/person/" + personId + "/tv_credits", b -> { }, JsonPersonCredits.class);
        return credits == null ? List.of() : titles(credits.cast());
    }

    /** One title per id (a person can hold several roles in one film), adult titles left out. */
    private static List<Title> titles(List<JsonItem> items) {
        if (items == null) {
            return List.of();
        }
        Map<Long, Title> byId = new LinkedHashMap<>();
        for (JsonItem item : items) {
            String title = firstNonBlank(item.title(), item.name());
            if (Boolean.TRUE.equals(item.adult()) || title == null) {
                continue;
            }
            byId.putIfAbsent(item.id(), new Title(item.id(), title,
                    year(firstNonBlank(item.releaseDate(), item.firstAirDate())), pop(item.popularity())));
        }
        return new ArrayList<>(byId.values());
    }

    @Override
    public Optional<Named> findCompany(String name) {
        JsonPage page = get("/search/company", b -> b.queryParam("query", name), JsonPage.class);
        if (page == null || page.results() == null) {
            return Optional.empty();
        }
        return page.results().stream()
                .filter(item -> item.name() != null && item.name().equalsIgnoreCase(name))
                .findFirst()
                .map(item -> new Named(item.id(), item.name()));
    }

    @Override
    public Optional<Named> network(long networkId) {
        try {
            JsonItem item = get("/network/" + networkId, b -> { }, JsonItem.class);
            return item == null || item.name() == null ? Optional.empty() : Optional.of(new Named(item.id(), item.name()));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Collection> findCollection(String name) {
        JsonPage page = get("/search/collection", b -> b.queryParam("query", name), JsonPage.class);
        if (page == null || page.results() == null) {
            return Optional.empty();
        }
        String wanted = name.toLowerCase(Locale.ROOT);
        Optional<JsonItem> match = page.results().stream()
                .filter(item -> item.name() != null && item.name().toLowerCase(Locale.ROOT).startsWith(wanted))
                .findFirst();
        if (match.isEmpty()) {
            return Optional.empty();
        }
        JsonCollection collection = get("/collection/" + match.get().id(), b -> { }, JsonCollection.class);
        if (collection == null) {
            return Optional.empty();
        }
        return Optional.of(new Collection(collection.id(), collection.name(), titles(collection.parts())));
    }

    // ---- HTTP --------------------------------------------------------------------------

    private <T> T get(String path, java.util.function.Consumer<UriBuilder> query, Class<T> type) {
        Function<UriBuilder, URI> uri = b -> {
            b.path(path);
            query.accept(b);
            b.queryParam("language", props.language());
            if (!props.isBearerToken()) {
                b.queryParam("api_key", props.apiKey());
            }
            return b.build();
        };
        for (int attempt = 1; ; attempt++) {
            pace();
            try {
                return http.get().uri(uri).retrieve().body(type);
            } catch (HttpClientErrorException.TooManyRequests e) {
                if (attempt >= MAX_TRIES) {
                    throw new TmdbUnavailableException("TMDB kept saying slow down", e);
                }
                sleep(retryAfter(e));
            } catch (HttpClientErrorException.NotFound e) {
                throw e;
            } catch (RestClientException e) {
                // the message can contain the URL, and with it the api key, so it is not logged
                log.warn("TMDB call failed: {} {}", path, e.getClass().getSimpleName());
                throw new TmdbUnavailableException("TMDB is unavailable", e);
            }
        }
    }

    private synchronized void pace() {
        long wait = lastCallNanos + spacing.toNanos() - System.nanoTime();
        if (wait > 0) {
            sleep(Duration.ofNanos(wait));
        }
        lastCallNanos = System.nanoTime();
    }

    private static Duration retryAfter(HttpClientErrorException e) {
        String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        try {
            return Duration.ofSeconds(Math.min(30, Math.max(1, Long.parseLong(Objects.requireNonNull(header).strip()))));
        } catch (RuntimeException ignored) {
            return Duration.ofSeconds(2);
        }
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TmdbUnavailableException("Interrupted while waiting for TMDB", e);
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a;
        }
        return b != null && !b.isBlank() ? b : null;
    }

    private static double pop(Double popularity) {
        return popularity == null ? 0 : popularity;
    }

    /** TMDB dates look like "2010-07-15" and are sometimes empty. */
    static Integer year(String date) {
        if (date == null || date.length() < 4) {
            return null;
        }
        try {
            return Integer.parseInt(date.substring(0, 4));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---- TMDB JSON ---------------------------------------------------------------------

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JsonPage(List<JsonItem> results,
                    @JsonProperty("total_pages") Integer totalPages,
                    @JsonProperty("total_results") Integer totalResults) {
    }

    /** A movie, show, person, company, network or collection: TMDB leaves out what does not apply. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record JsonItem(long id, String title, String name, Boolean adult,
                    @JsonProperty("release_date") String releaseDate,
                    @JsonProperty("first_air_date") String firstAirDate,
                    Double popularity, String job) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JsonCastMember(long id, String name, Boolean adult, Double popularity, Integer order, String job) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JsonCredits(List<JsonCastMember> cast, List<JsonCastMember> crew) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JsonPersonCredits(List<JsonItem> cast, List<JsonItem> crew) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JsonCollection(long id, String name, List<JsonItem> parts) {
    }
}
