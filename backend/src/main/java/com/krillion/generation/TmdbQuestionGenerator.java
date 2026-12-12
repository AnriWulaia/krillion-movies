package com.krillion.generation;

import com.krillion.daily.DailySet;
import com.krillion.daily.DailySetCreator;
import com.krillion.daily.DailySetQuestion;
import com.krillion.daily.DailySetQuestionRepository;
import com.krillion.daily.DailySetRepository;
import com.krillion.generation.QuestionFactory.Kind;
import com.krillion.question.Question;
import com.krillion.question.QuestionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Fills a day with 7 prompts built from TMDB, each stored with every correct answer. Runs from
 * DailyScheduler for today and tomorrow, so a day is normally ready a day ahead; if TMDB is down
 * the scheduler simply tries again on its next run.
 *
 * All TMDB reading happens before anything is saved, and the day is saved in one transaction,
 * so a day is either complete or not there at all.
 */
public class TmdbQuestionGenerator implements DailySetCreator {

    private static final Logger log = LoggerFactory.getLogger(TmdbQuestionGenerator.class);
    static final int PROMPTS_PER_DAY = 7;

    private final QuestionFactory factory;
    private final GeneratorProperties props;
    private final DailySetRepository dailySets;
    private final DailySetQuestionRepository dailySetQuestions;
    private final QuestionRepository questions;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public TmdbQuestionGenerator(QuestionFactory factory, GeneratorProperties props, DailySetRepository dailySets,
                                 DailySetQuestionRepository dailySetQuestions, QuestionRepository questions,
                                 JdbcTemplate jdbc, TransactionTemplate tx) {
        this.factory = factory;
        this.props = props;
        this.dailySets = dailySets;
        this.dailySetQuestions = dailySetQuestions;
        this.questions = questions;
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Override
    public void createFor(LocalDate date) {
        if (dailySets.findByPlayDate(date).isPresent()) {
            return;
        }
        long started = System.currentTimeMillis();
        List<QuestionDraft> drafts = draftDay(date);
        tx.executeWithoutResult(status -> save(date, drafts));
        log.info("Generated the daily set for {} in {} ms:{}", date, System.currentTimeMillis() - started,
                drafts.stream().map(d -> "\n  " + d.text() + " (" + d.answers().size() + " answers)").reduce("", String::concat));
    }

    /** The 7 prompts for a date, read from TMDB. Throws when a full day can't be made. */
    List<QuestionDraft> draftDay(LocalDate date) {
        Random random = new Random(date.toEpochDay() * 31 + System.nanoTime());
        Set<String> used = new HashSet<>(questions.findAnchorKeysPlayedSince(date.minusDays(props.avoidRepeatDays())));

        List<Kind> plan = new ArrayList<>(List.of(
                Kind.DIRECTOR, Kind.ACTOR_MOVIES, Kind.CAST, Kind.GENRE_DECADE,
                random.nextBoolean() ? Kind.STUDIO : Kind.FRANCHISE,
                random.nextBoolean() ? Kind.NETWORK : Kind.ACTOR_TV,
                Kind.LANGUAGE_GENRE));
        Collections.shuffle(plan, random);

        List<QuestionDraft> day = new ArrayList<>();
        for (Kind kind : plan) {
            QuestionDraft draft = tryKind(kind, props.triesPerPrompt(), random, used);
            if (draft == null) {
                // this kind had a bad run: any other kind will do
                List<Kind> others = new ArrayList<>(List.of(Kind.values()));
                others.remove(kind);
                Collections.shuffle(others, random);
                for (Kind other : others) {
                    draft = tryKind(other, 2, random, used);
                    if (draft != null) {
                        break;
                    }
                }
            }
            if (draft == null) {
                throw new IllegalStateException("Could not build prompt " + (day.size() + 1) + " for " + date);
            }
            used.add(draft.anchorKey());
            day.add(draft);
        }
        return day;
    }

    private QuestionDraft tryKind(Kind kind, int tries, Random random, Set<String> used) {
        for (int i = 0; i < tries; i++) {
            var draft = factory.build(kind, random, anchor -> !used.contains(anchor));
            if (draft.isPresent()) {
                return draft.get();
            }
        }
        return null;
    }

    private void save(LocalDate date, List<QuestionDraft> drafts) {
        if (dailySets.findByPlayDate(date).isPresent()) {
            return;   // made elsewhere while this one was reading TMDB
        }
        DailySet set = dailySets.save(new DailySet(date));
        int position = 1;
        for (QuestionDraft d : drafts) {
            String mediaType = d.acceptedType().value();
            Question q = questions.save(new Question(d.text(), d.ruleType(), d.ruleParams(), mediaType,
                    d.anchorKey(), sha256(d.ruleType() + "|" + d.ruleParams() + "|" + date), d.answers().size()));
            jdbc.batchUpdate("""
                            INSERT INTO question_valid_answer (question_id, media_type, tmdb_id, title, year, popularity)
                            VALUES (?, ?, ?, ?, ?, ?)""",
                    d.answers(), 500, (ps, a) -> {
                        ps.setLong(1, q.getId());
                        ps.setString(2, mediaType);
                        ps.setLong(3, a.id());
                        ps.setString(4, a.title().length() > 300 ? a.title().substring(0, 300) : a.title());
                        ps.setObject(5, a.year());
                        ps.setBigDecimal(6, popularity(a.popularity()));
                    });
            dailySetQuestions.save(new DailySetQuestion(set.getId(), position++, q.getId()));
        }
    }

    private static BigDecimal popularity(double p) {
        double clamped = Double.isFinite(p) ? Math.max(0, Math.min(p, 9_999_999)) : 0;
        return BigDecimal.valueOf(clamped).setScale(3, RoundingMode.HALF_UP);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
