package com.krillion.dev;

import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetQuestion;
import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetCreator;
import com.krillion.daily.DailySetRepository;
import com.krillion.daily.GameDay;
import com.krillion.question.Question;
import com.krillion.question.QuestionRepository;
import com.krillion.question.QuestionValidAnswer;
import com.krillion.question.QuestionValidAnswerRepository;
import com.krillion.question.RuleType;
import com.krillion.question.TmdbType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;

/**
 * DEV ONLY. Fills a day with the same 7 hand-made questions. Switched on with "krillion.dev-seed: true".
 * - Creates today's set on startup; DailyScheduler asks it for tomorrow's ahead of time.
 * - Does nothing if the set already exists, so restarting never creates duplicates.
 * - Each date gets its own copies of the questions (the date is part of the hash), so a player's
 *   attempts from yesterday don't block the same question today.
 */
@Component
@ConditionalOnProperty(name = "krillion.dev-seed", havingValue = "true")
public class DevDataSeeder implements CommandLineRunner, DailySetCreator {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final GameDay gameDay;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final QuestionRepository questions;
    private final QuestionValidAnswerRepository validAnswers;

    public DevDataSeeder(GameDay gameDay,
                         DailySetRepository dailySets,
                         DailySetQuestionRepository dailySetQuestions,
                         QuestionRepository questions,
                         QuestionValidAnswerRepository validAnswers) {
        this.gameDay = gameDay;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.questions = questions;
        this.validAnswers = validAnswers;
    }

    @Override
    @Transactional  // a call to createFor from inside this class doesn't go through its proxy
    public void run(String... args) {
        createFor(gameDay.today());
    }

    @Override
    @Transactional
    public void createFor(LocalDate date) {
        if (dailySets.findByPlayDate(date).isPresent()) {
            log.info("Dev seed: the daily set for {} already exists, nothing to do", date);
            return;
        }

        DailySet set = dailySets.save(new DailySet(date));
        int position = 1;
        for (Seed seed : seeds()) {
            Question question = findOrCreate(seed, date);
            dailySetQuestions.save(new DailySetQuestion(set.getId(), position++, question.getId()));
        }
        log.info("Dev seed: created the daily set for {} with {} questions", date, position - 1);
    }

    private Question findOrCreate(Seed seed, LocalDate date) {
        String hash = sha256(seed.ruleType() + "|" + seed.ruleParams() + "|" + date);
        return questions.findByQuestionHash(hash).orElseGet(() -> {
            String mediaType = seed.acceptedType().value();
            Question question = questions.save(new Question(
                    seed.text(), seed.ruleType(), seed.ruleParams(), mediaType,
                    seed.anchorKey(), hash, seed.answers().size()));
            for (Answer a : seed.answers()) {
                validAnswers.save(new QuestionValidAnswer(
                        question.getId(), mediaType, a.tmdbId(), a.title(), a.year(),
                        BigDecimal.valueOf(a.popularity())));
            }
            return question;
        });
    }

    // ---- sample data -----------------------------------------------------------------

    private record Answer(long tmdbId, String title, Integer year, double popularity) {
    }

    private record Seed(String text, RuleType ruleType, String ruleParams, TmdbType acceptedType,
                        String anchorKey, List<Answer> answers) {
    }

    private static Answer a(long tmdbId, String title, Integer year, double popularity) {
        return new Answer(tmdbId, title, year, popularity);
    }

    private static List<Seed> seeds() {
        return List.of(
                new Seed("Name a movie directed by Christopher Nolan",
                        RuleType.DIRECTOR_FILMOGRAPHY, "{\"personId\":525}", TmdbType.MOVIE, "person:525",
                        List.of(
                                a(11660, "Following", 1998, 8),
                                a(77, "Memento", 2000, 35),
                                a(320, "Insomnia", 2002, 20),
                                a(272, "Batman Begins", 2005, 60),
                                a(1124, "The Prestige", 2006, 45),
                                a(155, "The Dark Knight", 2008, 100),
                                a(27205, "Inception", 2010, 95),
                                a(49026, "The Dark Knight Rises", 2012, 70),
                                a(157336, "Interstellar", 2014, 90),
                                a(374720, "Dunkirk", 2017, 45),
                                a(577922, "Tenet", 2020, 40),
                                a(872585, "Oppenheimer", 2023, 85))),

                new Seed("Name a movie starring Tom Hanks",
                        RuleType.ACTOR_FILMOGRAPHY, "{\"personId\":31}", TmdbType.MOVIE, "person:31",
                        List.of(
                                a(13, "Forrest Gump", 1994, 90),
                                a(857, "Saving Private Ryan", 1998, 70),
                                a(8358, "Cast Away", 2000, 60),
                                a(497, "The Green Mile", 1999, 65),
                                a(568, "Apollo 13", 1995, 45),
                                a(640, "Catch Me If You Can", 2002, 55),
                                a(594, "The Terminal", 2004, 30),
                                a(862, "Toy Story", 1995, 95),
                                a(109424, "Captain Phillips", 2013, 35),
                                a(363676, "Sully", 2016, 30))),

                new Seed("Name an actor who appeared in Inception",
                        RuleType.CAST_OF_TITLE, "{\"movieId\":27205}", TmdbType.PERSON, "movie:27205",
                        List.of(
                                a(6193, "Leonardo DiCaprio", null, 100),
                                a(24045, "Joseph Gordon-Levitt", null, 50),
                                a(27578, "Elliot Page", null, 45),
                                a(2524, "Tom Hardy", null, 70),
                                a(2037, "Cillian Murphy", null, 65),
                                a(8293, "Marion Cotillard", null, 40),
                                a(3895, "Michael Caine", null, 45))),

                new Seed("Name a horror movie from the 1980s",
                        RuleType.GENRE_DECADE, "{\"genreId\":27,\"decade\":1980}", TmdbType.MOVIE,
                        "genre:27|decade:1980",
                        List.of(
                                a(694, "The Shining", 1980, 80),
                                a(764, "The Evil Dead", 1981, 50),
                                a(377, "A Nightmare on Elm Street", 1984, 55),
                                a(4488, "Friday the 13th", 1980, 35),
                                a(1091, "The Thing", 1982, 60),
                                a(609, "Poltergeist", 1982, 45),
                                a(814, "An American Werewolf in London", 1981, 30))),

                new Seed("Name a TV series that aired on HBO",
                        RuleType.NETWORK, "{\"networkId\":49}", TmdbType.TV, "network:49",
                        List.of(
                                a(1399, "Game of Thrones", 2011, 100),
                                a(1398, "The Sopranos", 1999, 60),
                                a(1438, "The Wire", 2002, 55),
                                a(76331, "Succession", 2018, 60),
                                a(4613, "Band of Brothers", 2001, 40),
                                a(87108, "Chernobyl", 2019, 65),
                                a(46648, "True Detective", 2014, 45),
                                a(63247, "Westworld", 2016, 50),
                                a(85552, "Euphoria", 2019, 70),
                                a(100088, "The Last of Us", 2023, 85),
                                a(94997, "House of the Dragon", 2022, 75),
                                a(4547, "Curb Your Enthusiasm", 2000, 25))),

                new Seed("Name a movie made by A24",
                        RuleType.STUDIO, "{\"companyId\":41077}", TmdbType.MOVIE, "company:41077",
                        List.of(
                                a(545611, "Everything Everywhere All at Once", 2022, 85),
                                a(493922, "Hereditary", 2018, 60),
                                a(530385, "Midsommar", 2019, 55),
                                a(376867, "Moonlight", 2016, 40),
                                a(391713, "Lady Bird", 2017, 35),
                                a(264660, "Ex Machina", 2015, 50),
                                a(503919, "The Lighthouse", 2019, 30),
                                a(473033, "Uncut Gems", 2019, 40),
                                a(785084, "The Whale", 2022, 35),
                                a(666277, "Past Lives", 2023, 30))),

                new Seed("Name a Pixar movie",
                        RuleType.STUDIO, "{\"companyId\":3}", TmdbType.MOVIE, "company:3",
                        List.of(
                                a(862, "Toy Story", 1995, 95),
                                a(12, "Finding Nemo", 2003, 85),
                                a(14160, "Up", 2009, 75),
                                a(10681, "WALL-E", 2008, 70),
                                a(150540, "Inside Out", 2015, 70),
                                a(354912, "Coco", 2017, 65),
                                a(2062, "Ratatouille", 2007, 60),
                                a(9806, "The Incredibles", 2004, 65),
                                a(585, "Monsters, Inc.", 2001, 60),
                                a(10193, "Toy Story 3", 2010, 55),
                                a(508442, "Soul", 2020, 40),
                                a(920, "Cars", 2006, 45))));
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
