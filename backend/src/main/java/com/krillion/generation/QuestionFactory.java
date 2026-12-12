package com.krillion.generation;

import com.krillion.generation.TmdbCatalog.CastMember;
import com.krillion.generation.TmdbCatalog.Named;
import com.krillion.generation.TmdbCatalog.Page;
import com.krillion.generation.TmdbCatalog.Title;
import com.krillion.question.RuleType;
import com.krillion.question.TmdbType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * Builds one prompt of a given kind from TMDB, with every correct answer. Each kind picks its
 * subject at random from well-known material (the most voted movies and shows, curated studios,
 * networks and franchises), and gives up (empty) when the subject has too few or too many answers
 * or was asked recently.
 */
public class QuestionFactory {

    /** The kinds of prompt the generator can make. */
    public enum Kind {
        DIRECTOR, ACTOR_MOVIES, ACTOR_TV, CAST, GENRE_DECADE, STUDIO, NETWORK, FRANCHISE, LANGUAGE_GENRE
    }

    /** TMDB movie genre ids and how they read in a prompt. */
    static final Map<Integer, String> GENRES = Map.ofEntries(
            Map.entry(27, "horror"), Map.entry(35, "comedy"), Map.entry(878, "science fiction"),
            Map.entry(16, "animated"), Map.entry(37, "western"), Map.entry(53, "thriller"),
            Map.entry(10749, "romance"), Map.entry(10752, "war"), Map.entry(80, "crime"),
            Map.entry(14, "fantasy"), Map.entry(28, "action"), Map.entry(9648, "mystery"));

    static final List<Integer> DECADES = List.of(1950, 1960, 1970, 1980, 1990, 2000, 2010);

    /** Original languages and their adjective. */
    static final Map<String, String> LANGUAGES = Map.of(
            "ko", "Korean", "ja", "Japanese", "fr", "French", "es", "Spanish", "it", "Italian",
            "de", "German", "hi", "Hindi", "sv", "Swedish", "da", "Danish", "zh", "Chinese");

    static final List<Integer> LANGUAGE_GENRES = List.of(27, 35, 53, 16, 10749, 80, 28, 878);

    /** Looked up by exact name; a name TMDB doesn't have is simply skipped. */
    static final List<String> STUDIOS = List.of(
            "A24", "Pixar", "Studio Ghibli", "Blumhouse Productions", "Marvel Studios", "Lucasfilm Ltd.",
            "DreamWorks Animation", "Walt Disney Animation Studios", "Illumination", "Laika",
            "Legendary Pictures", "Neon", "Amblin Entertainment", "Working Title Films", "Hammer Films",
            "Searchlight Pictures", "Focus Features", "New Line Cinema", "Plan B Entertainment");

    /** TMDB network ids; the prompt uses the name TMDB returns, and a large network is skipped by maxAnswers. */
    static final List<Long> NETWORKS = List.of(49L, 174L, 88L, 67L, 453L, 2552L, 2739L, 1024L,
            6L, 2L, 16L, 19L, 56L, 13L, 4L, 80L, 71L);

    /** Looked up as the start of a TMDB collection name. */
    static final List<String> FRANCHISES = List.of(
            "Harry Potter", "The Lord of the Rings", "Star Wars", "James Bond", "Mission: Impossible",
            "The Fast and the Furious", "Jurassic Park", "Toy Story", "Pirates of the Caribbean",
            "The Hunger Games", "Alien", "Rocky", "Indiana Jones", "Back to the Future", "The Matrix",
            "Shrek", "Despicable Me", "John Wick", "Halloween", "Friday the 13th",
            "A Nightmare on Elm Street", "Saw", "Planet of the Apes", "The Terminator", "Die Hard",
            "X-Men", "Transformers", "The Twilight", "Ocean's", "The Godfather", "Scream",
            "Final Destination", "Mad Max", "Ice Age", "Kung Fu Panda", "How to Train Your Dragon",
            "The Conjuring");

    /** TMDB never serves more than 500 pages of a discover query. */
    private static final int TMDB_MAX_PAGES = 500;

    private final TmdbCatalog tmdb;
    private final GeneratorProperties props;

    public QuestionFactory(TmdbCatalog tmdb, GeneratorProperties props) {
        this.tmdb = tmdb;
        this.props = props;
    }

    /**
     * @param anchorFree says whether a subject ("person:525") may be used: not asked recently and not
     *                   already in this day
     */
    public Optional<QuestionDraft> build(Kind kind, Random random, Predicate<String> anchorFree) {
        return switch (kind) {
            case DIRECTOR -> director(random, anchorFree);
            case ACTOR_MOVIES -> actorMovies(random, anchorFree);
            case ACTOR_TV -> actorTv(random, anchorFree);
            case CAST -> cast(random, anchorFree);
            case GENRE_DECADE -> genreDecade(random, anchorFree);
            case STUDIO -> studio(random, anchorFree);
            case NETWORK -> network(random, anchorFree);
            case FRANCHISE -> franchise(random, anchorFree);
            case LANGUAGE_GENRE -> languageGenre(random, anchorFree);
        };
    }

    // ---- people and titles -------------------------------------------------------------

    private Optional<QuestionDraft> director(Random random, Predicate<String> anchorFree) {
        Title movie = famousMovie(random);
        if (movie == null) {
            return Optional.empty();
        }
        for (Named director : tmdb.movieDirectors(movie.id())) {
            String anchor = "person:" + director.id();
            if (!anchorFree.test(anchor)) {
                continue;
            }
            List<Title> films = tmdb.personMoviesDirected(director.id());
            return draft("Name a movie directed by " + director.name(), RuleType.DIRECTOR_FILMOGRAPHY,
                    "{\"personId\":" + director.id() + "}", TmdbType.MOVIE, anchor, films, props.minAnswers());
        }
        return Optional.empty();
    }

    private Optional<QuestionDraft> actorMovies(Random random, Predicate<String> anchorFree) {
        Title movie = famousMovie(random);
        if (movie == null) {
            return Optional.empty();
        }
        CastMember actor = pickTopBilled(tmdb.movieCast(movie.id()), random, anchorFree);
        if (actor == null) {
            return Optional.empty();
        }
        return draft("Name a movie " + actor.name() + " appeared in", RuleType.ACTOR_FILMOGRAPHY,
                "{\"personId\":" + actor.id() + "}", TmdbType.MOVIE, "person:" + actor.id(),
                tmdb.personMovieCast(actor.id()), props.minAnswers());
    }

    private Optional<QuestionDraft> actorTv(Random random, Predicate<String> anchorFree) {
        Page page = tmdb.discoverTv(Map.of("sort_by", "vote_count.desc"), 1 + random.nextInt(8));
        if (page.results().isEmpty()) {
            return Optional.empty();
        }
        Title show = page.results().get(random.nextInt(page.results().size()));
        CastMember actor = pickTopBilled(tmdb.tvCast(show.id()), random, anchorFree);
        if (actor == null) {
            return Optional.empty();
        }
        return draft("Name a TV show " + actor.name() + " appeared in", RuleType.ACTOR_TV,
                "{\"personId\":" + actor.id() + "}", TmdbType.TV, "person:" + actor.id(),
                tmdb.personTvCast(actor.id()), props.minAnswers());
    }

    private Optional<QuestionDraft> cast(Random random, Predicate<String> anchorFree) {
        Title movie = famousMovie(random);
        if (movie == null || !anchorFree.test("movie:" + movie.id())) {
            return Optional.empty();
        }
        List<Title> people = tmdb.movieCast(movie.id()).stream()
                .map(c -> new Title(c.id(), c.name(), null, c.popularity()))
                .toList();
        String title = movie.title() + (movie.year() == null ? "" : " (" + movie.year() + ")");
        return draft("Name an actor who appeared in " + title, RuleType.CAST_OF_TITLE,
                "{\"movieId\":" + movie.id() + "}", TmdbType.PERSON, "movie:" + movie.id(), people,
                Math.max(8, props.minAnswers()));
    }

    /** One of the most voted movies on TMDB: the ones most players will know. */
    private Title famousMovie(Random random) {
        Page page = tmdb.discoverMovies(Map.of("sort_by", "vote_count.desc"), 1 + random.nextInt(15));
        return page.results().isEmpty() ? null : page.results().get(random.nextInt(page.results().size()));
    }

    /** One of the first four billed who hasn't been asked about recently. */
    private static CastMember pickTopBilled(List<CastMember> cast, Random random, Predicate<String> anchorFree) {
        List<CastMember> top = new ArrayList<>(cast.stream().limit(4)
                .filter(c -> anchorFree.test("person:" + c.id()))
                .toList());
        return top.isEmpty() ? null : top.get(random.nextInt(top.size()));
    }

    // ---- whole catalogues: every matching title is fetched -----------------------------

    private Optional<QuestionDraft> genreDecade(Random random, Predicate<String> anchorFree) {
        List<Integer> genres = new ArrayList<>(GENRES.keySet());
        int genre = genres.get(random.nextInt(genres.size()));
        int decade = DECADES.get(random.nextInt(DECADES.size()));
        String anchor = "genre:" + genre + ":" + decade;
        if (!anchorFree.test(anchor)) {
            return Optional.empty();
        }
        Map<String, String> params = Map.of(
                "with_genres", String.valueOf(genre),
                "primary_release_date.gte", decade + "-01-01",
                "primary_release_date.lte", (decade + 9) + "-12-31",
                "sort_by", "popularity.desc");
        return fetchAll(tmdb::discoverMovies, params).flatMap(all -> draft(
                "Name " + withArticle(GENRES.get(genre)) + " movie from the " + decade + "s", RuleType.GENRE_DECADE,
                "{\"genreId\":" + genre + ",\"decade\":" + decade + "}", TmdbType.MOVIE, anchor, all, props.minAnswers()));
    }

    private Optional<QuestionDraft> studio(Random random, Predicate<String> anchorFree) {
        Optional<Named> company = tmdb.findCompany(STUDIOS.get(random.nextInt(STUDIOS.size())));
        if (company.isEmpty() || !anchorFree.test("company:" + company.get().id())) {
            return Optional.empty();
        }
        Named c = company.get();
        return fetchAll(tmdb::discoverMovies, Map.of("with_companies", String.valueOf(c.id()), "sort_by", "popularity.desc"))
                .flatMap(all -> draft("Name a movie made by " + c.name(), RuleType.STUDIO,
                        "{\"companyId\":" + c.id() + "}", TmdbType.MOVIE, "company:" + c.id(), all, props.minAnswers()));
    }

    private Optional<QuestionDraft> network(Random random, Predicate<String> anchorFree) {
        long id = NETWORKS.get(random.nextInt(NETWORKS.size()));
        if (!anchorFree.test("network:" + id)) {
            return Optional.empty();
        }
        Optional<Named> network = tmdb.network(id);
        if (network.isEmpty()) {
            return Optional.empty();
        }
        Named n = network.get();
        return fetchAll(tmdb::discoverTv, Map.of("with_networks", String.valueOf(id), "sort_by", "popularity.desc"))
                .flatMap(all -> draft("Name a TV series that aired on " + n.name(), RuleType.NETWORK,
                        "{\"networkId\":" + id + "}", TmdbType.TV, "network:" + id, all, props.minAnswers()));
    }

    private Optional<QuestionDraft> franchise(Random random, Predicate<String> anchorFree) {
        Optional<TmdbCatalog.Collection> found = tmdb.findCollection(FRANCHISES.get(random.nextInt(FRANCHISES.size())));
        if (found.isEmpty() || !anchorFree.test("collection:" + found.get().id())) {
            return Optional.empty();
        }
        TmdbCatalog.Collection c = found.get();
        String name = c.name().replaceFirst("(?i)\\s+collection$", "").strip();
        return draft("Name a movie from the " + name + " series", RuleType.FRANCHISE,
                "{\"collectionId\":" + c.id() + "}", TmdbType.MOVIE, "collection:" + c.id(), c.parts(),
                props.minFranchise());
    }

    private Optional<QuestionDraft> languageGenre(Random random, Predicate<String> anchorFree) {
        List<String> languages = new ArrayList<>(LANGUAGES.keySet());
        String language = languages.get(random.nextInt(languages.size()));
        int genre = LANGUAGE_GENRES.get(random.nextInt(LANGUAGE_GENRES.size()));
        String anchor = "lang:" + language + ":" + genre;
        if (!anchorFree.test(anchor)) {
            return Optional.empty();
        }
        Map<String, String> params = Map.of(
                "with_original_language", language,
                "with_genres", String.valueOf(genre),
                "sort_by", "popularity.desc");
        String text = "Name " + withArticle(LANGUAGES.get(language)) + " " + GENRES.get(genre) + " movie";
        return fetchAll(tmdb::discoverMovies, params).flatMap(all -> draft(text, RuleType.LANGUAGE_GENRE,
                "{\"language\":\"" + language + "\",\"genreId\":" + genre + "}", TmdbType.MOVIE, anchor, all,
                props.minAnswers()));
    }

    /**
     * Every result of a discover query, or empty when there are more than maxAnswers (a prompt with
     * thousands of right answers can't be stored whole, and a partial list would mark right answers wrong).
     */
    private Optional<List<Title>> fetchAll(BiFunction<Map<String, String>, Integer, Page> discover, Map<String, String> params) {
        Page first = discover.apply(params, 1);
        if (first.totalResults() > props.maxAnswers() || first.totalPages() > TMDB_MAX_PAGES) {
            return Optional.empty();
        }
        Map<Long, Title> all = new LinkedHashMap<>();
        first.results().forEach(t -> all.putIfAbsent(t.id(), t));
        for (int page = 2; page <= first.totalPages(); page++) {
            discover.apply(params, page).results().forEach(t -> all.putIfAbsent(t.id(), t));
        }
        return Optional.of(new ArrayList<>(all.values()));
    }

    private Optional<QuestionDraft> draft(String text, RuleType rule, String params, TmdbType type, String anchor,
                                          List<Title> answers, int min) {
        Map<Long, Title> unique = new LinkedHashMap<>();
        answers.forEach(t -> unique.putIfAbsent(t.id(), t));
        if (unique.size() < min || unique.size() > props.maxAnswers()) {
            return Optional.empty();
        }
        return Optional.of(new QuestionDraft(text, rule, params, type, anchor, List.copyOf(unique.values())));
    }

    static String withArticle(String word) {
        return ("aeiou".indexOf(Character.toLowerCase(word.charAt(0))) >= 0 ? "an " : "a ") + word;
    }
}
