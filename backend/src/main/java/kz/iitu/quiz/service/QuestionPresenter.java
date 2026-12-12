package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.OptionView;
import kz.iitu.quiz.entity.AnswerOption;
import kz.iitu.quiz.entity.Question;
import kz.iitu.quiz.entity.QuestionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * What a student may see of a question before answering it, shared by regular attempts and Live sessions.
 * Mixed lists are seeded, so reloading the page keeps their order.
 */
final class QuestionPresenter {

    /** {@code matches} is the mixed right-hand side of a MATCHING question, empty for the other types. */
    record Shown(List<OptionView> options, List<String> matches) {
    }

    private QuestionPresenter() {
    }

    static Shown show(Question question, boolean shuffleChoices, long seed) {
        List<AnswerOption> options = question.getOptions();
        return switch (question.getType()) {
            // The options of a typed question are its accepted answers: never sent.
            case FILL_BLANK, OPEN, SLIDE -> new Shown(List.of(), List.of());
            case ORDERING -> new Shown(numbered(mixed(options.stream().map(AnswerOption::getText).toList(), seed)),
                    List.of());
            case MATCHING -> new Shown(views(options),
                    mixed(options.stream().map(AnswerOption::getMatchText).toList(), seed));
            default -> {
                if (!shuffleChoices || question.getType() == QuestionType.TRUE_FALSE) {
                    yield new Shown(views(options), List.of());
                }
                List<AnswerOption> shuffled = new ArrayList<>(options);
                Collections.shuffle(shuffled, new Random(seed));
                List<OptionView> relabelled = new ArrayList<>();
                for (int i = 0; i < shuffled.size(); i++) {
                    relabelled.add(new OptionView(shuffled.get(i).getId(), letter(i), shuffled.get(i).getText()));
                }
                yield new Shown(relabelled, List.of());
            }
        };
    }

    /** The text of a slide; the explanation of a real question is only shown after the answer. */
    static String body(Question question) {
        return question.getType() == QuestionType.SLIDE ? question.getExplanation() : null;
    }

    private static List<OptionView> views(List<AnswerOption> options) {
        return options.stream().map(o -> new OptionView(o.getId(), o.getLetter(), o.getText())).toList();
    }

    /** Database ids grow in the right order and would give it away: the position is sent instead. */
    private static List<OptionView> numbered(List<String> texts) {
        List<OptionView> views = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) {
            views.add(new OptionView(i + 1L, letter(i), texts.get(i)));
        }
        return views;
    }

    /** A shuffled copy that never starts out solved. */
    private static List<String> mixed(List<String> texts, long seed) {
        List<String> mixed = new ArrayList<>(texts);
        Collections.shuffle(mixed, new Random(seed));
        if (mixed.equals(texts)) {
            Collections.rotate(mixed, 1);
        }
        return mixed;
    }

    private static String letter(int index) {
        return String.valueOf(AnswerOption.LETTERS.charAt(index));
    }

    // ---------------------------------------------------------------- after the answer

    /** A stored text answer as separate lines; pairs read "left → right". */
    static List<String> given(Question question, String textAnswer) {
        if (textAnswer == null) {
            return List.of();
        }
        return switch (question.getType()) {
            case ORDERING -> List.of(textAnswer.split("\n"));
            case MATCHING -> pairs(question, List.of(textAnswer.split("\n")));
            default -> List.of(textAnswer);
        };
    }

    /** The right answer of a question answered with texts; empty for choice types and open answers. */
    static List<String> solution(Question question) {
        return switch (question.getType()) {
            case FILL_BLANK, ORDERING -> question.getOptions().stream().map(AnswerOption::getText).toList();
            case MATCHING -> pairs(question, question.getOptions().stream().map(AnswerOption::getMatchText).toList());
            default -> List.of();
        };
    }

    private static List<String> pairs(Question question, List<String> right) {
        List<AnswerOption> left = question.getOptions();
        List<String> pairs = new ArrayList<>();
        for (int i = 0; i < Math.min(left.size(), right.size()); i++) {
            pairs.add(left.get(i).getText() + " → " + right.get(i));
        }
        return pairs;
    }
}
