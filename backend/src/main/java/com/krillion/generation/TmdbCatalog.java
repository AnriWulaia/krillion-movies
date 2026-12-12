package com.krillion.generation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The parts of TMDB the question generator reads. An interface so the generator can be tested
 * against a fake catalogue; {@link TmdbCatalogClient} is the real one.
 */
public interface TmdbCatalog {

    /** One page of /discover/movie with these query parameters (page is added by the caller). */
    Page discoverMovies(Map<String, String> params, int page);

    /** One page of /discover/tv with these query parameters. */
    Page discoverTv(Map<String, String> params, int page);

    /** The cast of a movie, top billed first. */
    List<CastMember> movieCast(long movieId);

    /** The director(s) of a movie. */
    List<Named> movieDirectors(long movieId);

    /** The cast of a TV show, top billed first. */
    List<CastMember> tvCast(long tvId);

    /** Every movie the person acted in. */
    List<Title> personMovieCast(long personId);

    /** Every movie the person directed. */
    List<Title> personMoviesDirected(long personId);

    /** Every TV show the person acted in. */
    List<Title> personTvCast(long personId);

    /** The company with exactly this name, if TMDB has one. */
    Optional<Named> findCompany(String name);

    /** The network's name, if the id exists. */
    Optional<Named> network(long networkId);

    /** The collection (franchise) whose name starts with this, with its movies. */
    Optional<Collection> findCollection(String name);

    /** A movie or show in a list; also used for people (year is then null). */
    record Title(long id, String title, Integer year, double popularity) {
    }

    record Named(long id, String name) {
    }

    record CastMember(long id, String name, double popularity, int order) {
    }

    record Collection(long id, String name, List<Title> parts) {
    }

    record Page(List<Title> results, int totalPages, int totalResults) {
    }
}
