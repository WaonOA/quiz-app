package kz.iitu.quiz.service;

import kz.iitu.quiz.entity.QuestionType;
import java.util.Locale;
import java.util.List;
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

    /** Longest typed answer that is stored. */
    static final int MAX_TEXT = 500;
    static final int MAX_OPEN_TEXT = 2000;

    /** An evaluated answer: the picked options, or the text as it is stored (one item per line). */
    public record Given(Set<AnswerOption> selected, String text, boolean correct) {

        static final Given NOTHING = new Given(Set.of(), null, false);

        public boolean isEmpty() {
            return selected.isEmpty() && text == null;
        }
    }

    /** Evaluates an answer to any question type. Input that does not fit the question counts as no answer. */
    public static Given evaluate(Question question, Collection<Long> optionIds, List<String> texts) {
        if (question.getType() == QuestionType.SLIDE) {
            return Given.NOTHING;
        }
        if (question.getType().isChoice()) {
            Set<AnswerOption> selected = resolve(question, optionIds);
            if (question.getType() == QuestionType.POLL && selected.size() != 1) {
                return Given.NOTHING;
            }
            return new Given(selected, null, isCorrect(question, selected));
        }
        if (texts == null || texts.isEmpty() || texts.stream().anyMatch(t -> t == null || t.isBlank())) {
            return Given.NOTHING;
        }
        return switch (question.getType()) {
            case FILL_BLANK -> {
                String typed = cut(clean(texts.get(0)), MAX_TEXT);
                boolean correct = question.getOptions().stream()
                        .anyMatch(o -> normalize(o.getText()).equals(normalize(typed)));
                yield new Given(Set.of(), typed, correct);
            }
            case ORDERING -> items(texts, question.getOptions().stream().map(AnswerOption::getText).toList());
            case MATCHING -> items(texts, question.getOptions().stream().map(AnswerOption::getMatchText).toList());
            default -> new Given(Set.of(), cut(texts.get(0).strip(), MAX_OPEN_TEXT), false);
        };
    }

    /** The given items must be the expected ones, each used once; the answer is correct in the same order. */
    private static Given items(List<String> texts, List<String> expected) {
        List<String> given = texts.stream().map(AnswerChecker::clean).toList();
        List<String> right = expected.stream().map(AnswerChecker::clean).toList();
        if (!given.stream().sorted().toList().equals(right.stream().sorted().toList())) {
            return Given.NOTHING;
        }
        return new Given(Set.of(), String.join("\n", given), given.equals(right));
    }

    /** One line without repeated spaces. */
    static String clean(String text) {
        return text == null ? "" : text.strip().replaceAll("\\s+", " ");
    }

    private static String normalize(String text) {
        return clean(text).toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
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
