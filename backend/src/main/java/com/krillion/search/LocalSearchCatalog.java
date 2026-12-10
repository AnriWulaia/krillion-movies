package com.krillion.search;

import com.krillion.question.QuestionValidAnswer;
import com.krillion.question.QuestionValidAnswerRepository;
import com.krillion.question.TmdbType;
import com.krillion.search.dto.SearchResult;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * DEV / TEST search without TMDB ("krillion.search.source: local"). It offers every answer stored
 * in the database (so correct guesses are possible) plus a fixed list of well-known decoys
 * (so wrong guesses are possible too). The decoys are chosen to be wrong for all seeded questions.
 */
@Component
public class LocalSearchCatalog {

    private record Decoy(TmdbType type, long tmdbId, String title, Integer year, String department) {
    }

    private static final List<Decoy> DECOYS = List.of(
            // movies: not Nolan, not Tom Hanks, not 1980s horror, not A24, not Pixar
            movie(603, "The Matrix", 1999), movie(597, "Titanic", 1997), movie(680, "Pulp Fiction", 1994),
            movie(238, "The Godfather", 1972), movie(329, "Jurassic Park", 1993), movie(19995, "Avatar", 2009),
            movie(98, "Gladiator", 2000), movie(550, "Fight Club", 1999), movie(24428, "The Avengers", 2012),
            movie(109445, "Frozen", 2013), movie(808, "Shrek", 2001), movie(496243, "Parasite", 2019),
            movie(475557, "Joker", 2019), movie(438631, "Dune", 2021), movie(346698, "Barbie", 2023),
            movie(419430, "Get Out", 2017), movie(348, "Alien", 1979), movie(948, "Halloween", 1978),
            movie(4232, "Scream", 1996), movie(9552, "The Exorcist", 1973), movie(414906, "The Batman", 2022),
            movie(49047, "Gravity", 2013), movie(37799, "The Social Network", 2010),
            movie(313369, "La La Land", 2016), movie(244786, "Whiplash", 2014),
            movie(120, "The Lord of the Rings: The Fellowship of the Ring", 2001),
            // tv: not HBO
            tv(1396, "Breaking Bad", 2008), tv(1668, "Friends", 1994), tv(66732, "Stranger Things", 2016),
            tv(2316, "The Office", 2005), tv(65494, "The Crown", 2016), tv(60059, "Better Call Saul", 2015),
            tv(82856, "The Mandalorian", 2019), tv(70523, "Dark", 2017), tv(19885, "Sherlock", 2010),
            tv(4607, "Lost", 2004),
            // people: not in the cast of Inception
            person(287, "Brad Pitt"), person(3894, "Christian Bale"), person(1892, "Matt Damon"),
            person(1813, "Anne Hathaway"), person(1245, "Scarlett Johansson"), person(192, "Morgan Freeman"),
            person(5064, "Meryl Streep"), person(500, "Tom Cruise"), person(234352, "Margot Robbie"),
            person(3223, "Robert Downey Jr."), person(31, "Tom Hanks"), person(6968, "Hugh Jackman"));

    private final QuestionValidAnswerRepository validAnswers;
    private final TmdbProperties props;

    public LocalSearchCatalog(QuestionValidAnswerRepository validAnswers, TmdbProperties props) {
        this.validAnswers = validAnswers;
        this.props = props;
    }

    /** @param type null searches all three types */
    @Transactional(readOnly = true)
    public List<SearchResult> search(TmdbType type, String query) {
        List<TmdbType> types = type == null ? List.of(TmdbType.values()) : List.of(type);
        String needle = query.toLowerCase(Locale.ROOT);

        // the same answer can belong to several questions (Toy Story is a Hanks film and a Pixar film)
        Map<String, SearchResult> found = new LinkedHashMap<>();
        for (TmdbType t : types) {
            for (QuestionValidAnswer a : validAnswers.findByIdMediaTypeAndTitleContainingIgnoreCase(t.value(), query)) {
                found.putIfAbsent(t.value() + ":" + a.getId().tmdbId(), new SearchResult(t.value(), a.getId().tmdbId(),
                        a.getTitle(), t == TmdbType.PERSON ? null : a.getYear(), null,
                        t == TmdbType.PERSON ? "Acting" : null));
            }
        }
        for (Decoy d : DECOYS) {
            if (types.contains(d.type()) && d.title().toLowerCase(Locale.ROOT).contains(needle)) {
                found.putIfAbsent(d.type().value() + ":" + d.tmdbId(),
                        new SearchResult(d.type().value(), d.tmdbId(), d.title(), d.year(), null, d.department()));
            }
        }

        // titles that start with the text first, then the rest, each alphabetically
        List<SearchResult> results = new ArrayList<>(found.values());
        results.sort(Comparator
                .comparing((SearchResult r) -> !r.title().toLowerCase(Locale.ROOT).startsWith(needle))
                .thenComparing(r -> r.title().toLowerCase(Locale.ROOT)));
        return results.stream().limit(props.maxResults()).toList();
    }

    private static Decoy movie(long id, String title, int year) {
        return new Decoy(TmdbType.MOVIE, id, title, year, null);
    }

    private static Decoy tv(long id, String title, int year) {
        return new Decoy(TmdbType.TV, id, title, year, null);
    }

    private static Decoy person(long id, String name) {
        return new Decoy(TmdbType.PERSON, id, name, null, "Acting");
    }
}
