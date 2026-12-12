package com.krillion.generation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/** A small, predictable TMDB for generator tests. Counts the discover calls it answers. */
class FakeCatalog implements TmdbCatalog {

    /** total results the fake reports for each kind of discover query */
    int genreTotal = 45;
    int companyTotal = 12;
    int languageTotal = 30;
    int networkTotal = 25;
    int discoverCalls;

    @Override
    public Page discoverMovies(Map<String, String> params, int page) {
        discoverCalls++;
        if ("vote_count.desc".equals(params.get("sort_by"))) {
            return famous(page);
        }
        if (params.containsKey("with_original_language")) {
            return page(300_000, languageTotal, 20, page, 1);
        }
        if (params.containsKey("with_companies")) {
            return page(200_000, companyTotal, 20, page, 1);
        }
        return page(100_000, genreTotal, 20, page, 1);
    }

    @Override
    public Page discoverTv(Map<String, String> params, int page) {
        discoverCalls++;
        if ("vote_count.desc".equals(params.get("sort_by"))) {
            return famous(page);
        }
        return page(400_000, networkTotal, 20, page, 1);
    }

    /** 20 well-known titles on every page, as TMDB's most-voted lists have hundreds of pages. */
    private static Page famous(int page) {
        Page p = page(page * 100L, 20, 20, 1, 1);
        return new Page(p.results(), 500, 10_000);
    }

    /** The given page of a result list of `total` titles numbered from `firstId`. */
    private static Page page(long firstId, int total, int perPage, int page, int unused) {
        int pages = (total + perPage - 1) / perPage;
        int from = (page - 1) * perPage;
        int to = Math.min(total, from + perPage);
        List<Title> results = new ArrayList<>();
        for (int i = from; i < to; i++) {
            results.add(new Title(firstId + i, "Title " + (firstId + i), 1990 + i % 30, 100 - i * 0.5));
        }
        return new Page(results, pages, total);
    }

    @Override
    public List<CastMember> movieCast(long movieId) {
        return IntStream.range(0, 12)
                .mapToObj(i -> new CastMember(10_000 + movieId * 20 + i, "Actor " + movieId + "-" + i, 50 - i, i))
                .toList();
    }

    @Override
    public List<Named> movieDirectors(long movieId) {
        return List.of(new Named(50_000 + movieId, "Director " + movieId));
    }

    @Override
    public List<CastMember> tvCast(long tvId) {
        return IntStream.range(0, 6)
                .mapToObj(i -> new CastMember(60_000 + tvId * 10 + i, "TV actor " + tvId + "-" + i, 30 - i, i))
                .toList();
    }

    @Override
    public List<Title> personMovieCast(long personId) {
        return titles(personId * 100, 10);
    }

    @Override
    public List<Title> personMoviesDirected(long personId) {
        return titles(personId * 100, 8);
    }

    @Override
    public List<Title> personTvCast(long personId) {
        return titles(personId * 100, 7);
    }

    private static List<Title> titles(long first, int n) {
        return IntStream.range(0, n).mapToObj(i -> new Title(first + i, "Credit " + (first + i), 2000 + i, 10 + i)).toList();
    }

    @Override
    public Optional<Named> findCompany(String name) {
        return Optional.of(new Named(Math.abs(name.hashCode()) % 100_000, name));
    }

    @Override
    public Optional<Named> network(long networkId) {
        return Optional.of(new Named(networkId, "Network " + networkId));
    }

    @Override
    public Optional<Collection> findCollection(String name) {
        return Optional.of(new Collection(Math.abs(name.hashCode()) % 100_000, name + " Collection", titles(900_000, 5)));
    }
}
