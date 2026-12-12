package com.krillion.generation;

import com.krillion.generation.QuestionFactory.Kind;
import com.krillion.question.RuleType;
import com.krillion.question.TmdbType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class QuestionFactoryTest {

    private final FakeCatalog tmdb = new FakeCatalog();

    private QuestionFactory factory(int maxAnswers) {
        return new QuestionFactory(tmdb, new GeneratorProperties(true, 6, 3, maxAnswers, 90, 6,
                Duration.ZERO, Duration.ofSeconds(5)));
    }

    private Optional<QuestionDraft> build(Kind kind) {
        return factory(3000).build(kind, new Random(7), anchor -> true);
    }

    @Test
    void everyKindBuildsAPromptWithItsAnswers() {
        for (Kind kind : Kind.values()) {
            QuestionDraft d = build(kind).orElseThrow(() -> new AssertionError(kind + " built nothing"));
            assertThat(d.text()).startsWith("Name ");
            assertThat(d.answers()).isNotEmpty();
            assertThat(d.anchorKey()).contains(":");
            assertThat(d.ruleParams()).startsWith("{").endsWith("}");
        }
    }

    @Test
    void wholeCataloguesAreFetchedPageByPage() {
        QuestionDraft d = build(Kind.GENRE_DECADE).orElseThrow();
        // 45 results over 3 pages: every one is a valid answer
        assertThat(d.answers()).hasSize(45);
        assertThat(d.ruleType()).isEqualTo(RuleType.GENRE_DECADE);
        assertThat(d.text()).matches("Name an? [a-z ]+ movie from the \\d{4}s");
    }

    @Test
    void castPromptsTakePeopleAsAnswers() {
        QuestionDraft d = build(Kind.CAST).orElseThrow();
        assertThat(d.acceptedType()).isEqualTo(TmdbType.PERSON);
        assertThat(d.answers()).hasSize(12);
        assertThat(d.text()).startsWith("Name an actor who appeared in Title ");
    }

    @Test
    void franchiseNamesLoseTheirCollectionSuffix() {
        QuestionDraft d = build(Kind.FRANCHISE).orElseThrow();
        assertThat(d.text()).startsWith("Name a movie from the ").endsWith(" series").doesNotContain("Collection");
    }

    @Test
    void tooManyAnswersIsSkippedWithoutReadingEveryPage() {
        tmdb.genreTotal = 5000;
        assertThat(factory(3000).build(Kind.GENRE_DECADE, new Random(1), a -> true)).isEmpty();
        assertThat(tmdb.discoverCalls).isEqualTo(1);
    }

    @Test
    void tooFewAnswersIsSkipped() {
        tmdb.companyTotal = 3;
        assertThat(build(Kind.STUDIO)).isEmpty();
    }

    @Test
    void recentlyAskedSubjectsAreSkipped() {
        for (Kind kind : Kind.values()) {
            assertThat(factory(3000).build(kind, new Random(3), anchor -> false)).as(kind.name()).isEmpty();
        }
    }

    @Test
    void articlesFollowTheSound() {
        assertThat(QuestionFactory.withArticle("animated")).isEqualTo("an animated");
        assertThat(QuestionFactory.withArticle("Korean")).isEqualTo("a Korean");
        assertThat(QuestionFactory.withArticle("Italian")).isEqualTo("an Italian");
    }
}
