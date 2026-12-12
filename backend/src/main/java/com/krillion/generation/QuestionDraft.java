package com.krillion.generation;

import com.krillion.question.RuleType;
import com.krillion.question.TmdbType;

import java.util.List;

/**
 * A prompt built from TMDB, not saved yet: its text, the rule behind it and every correct answer.
 *
 * @param anchorKey what the prompt is about ("person:525", "company:41077"), so it isn't asked again soon
 */
public record QuestionDraft(String text, RuleType ruleType, String ruleParams, TmdbType acceptedType,
                            String anchorKey, List<TmdbCatalog.Title> answers) {
}
