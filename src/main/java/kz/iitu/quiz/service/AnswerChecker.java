package kz.iitu.quiz.service;

import kz.iitu.quiz.entity.AnswerOption;
import kz.iitu.quiz.entity.Question;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/** Server-side answer evaluation, shared by regular attempts and Live sessions. */
public final class AnswerChecker {

    private AnswerChecker() {
    }

    /**
     * An answer is correct only if the chosen options are exactly the correct ones (all-or-nothing).
     * For SINGLE_CHOICE / TRUE_FALSE that means exactly the one correct option was chosen;
     * for MULTIPLE_CHOICE every correct option and no wrong one.
     */
    public static boolean isCorrect(Question question, Collection<AnswerOption> selected) {
        if (selected == null || selected.isEmpty()) {
            return false;
        }
        Set<Long> correctIds = question.getOptions().stream()
                .filter(AnswerOption::isCorrect)
                .map(AnswerOption::getId)
                .collect(Collectors.toSet());
        Set<Long> selectedIds = selected.stream().map(AnswerOption::getId).collect(Collectors.toSet());
        if (selectedIds.size() != selected.size()) {
            return false; // duplicates or options without id — never matches
        }
        return !correctIds.isEmpty() && correctIds.equals(selectedIds);
    }

    /** Keeps only options that belong to the question (ignores foreign/unknown ids). */
    public static Set<AnswerOption> resolve(Question question, Collection<Long> optionIds) {
        if (optionIds == null || optionIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> ids = Set.copyOf(optionIds);
        return question.getOptions().stream()
                .filter(o -> ids.contains(o.getId()))
                .collect(Collectors.toSet());
    }
}
