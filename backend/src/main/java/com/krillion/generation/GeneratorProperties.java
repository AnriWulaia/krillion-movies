package com.krillion.generation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings for building each day's prompts from TMDB (krillion.generator.*).
 *
 * @param enabled        build days from TMDB; needs TMDB_API_KEY and the dev seed off
 * @param minAnswers     a prompt needs at least this many correct answers (franchises: minFranchise)
 * @param minFranchise   a franchise needs at least this many movies
 * @param maxAnswers     a prompt with more correct answers than this is skipped: every one of them is
 *                       stored, so a player who names an obscure but right answer still scores
 * @param avoidRepeatDays the same person, title, studio or network is not asked again within this many days
 * @param triesPerPrompt how many candidates a prompt slot tries before falling back to another kind
 * @param callSpacing    the gap between TMDB calls while generating
 * @param readTimeout    TMDB read timeout while generating
 */
@ConfigurationProperties(prefix = "krillion.generator")
public record GeneratorProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("6") int minAnswers,
        @DefaultValue("3") int minFranchise,
        @DefaultValue("3000") int maxAnswers,
        @DefaultValue("90") int avoidRepeatDays,
        @DefaultValue("6") int triesPerPrompt,
        @DefaultValue("30ms") Duration callSpacing,
        @DefaultValue("15s") Duration readTimeout) {
}
