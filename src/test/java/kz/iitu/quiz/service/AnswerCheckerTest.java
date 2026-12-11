package kz.iitu.quiz.service;

import kz.iitu.quiz.entity.AnswerOption;
import kz.iitu.quiz.entity.Question;
import kz.iitu.quiz.entity.QuestionType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AnswerCheckerTest {

    /** Builds a question whose option ids are 1..n; {@code correct} are 0-based indexes. */
    static Question question(QuestionType type, int options, Set<Integer> correct) {
        Question q = new Question(type, "Q", 30, 0);
        q.setId(1L);
        for (int i = 0; i < options; i++) {
            AnswerOption o = new AnswerOption("o" + i, correct.contains(i), i);
            o.setId((long) i + 1);
            q.addOption(o);
        }
        return q;
    }

    private static Set<AnswerOption> pick(Question q, int... indexes) {
        Set<AnswerOption> set = new java.util.HashSet<>();
        for (int i : indexes) {
            set.add(q.getOptions().get(i));
        }
        return set;
    }

    @Test
    void singleChoice() {
        Question q = question(QuestionType.SINGLE_CHOICE, 4, Set.of(2));
        assertThat(AnswerChecker.isCorrect(q, pick(q, 2))).isTrue();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 1))).isFalse();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 1, 2))).isFalse();
        assertThat(AnswerChecker.isCorrect(q, Set.of())).isFalse();
        assertThat(AnswerChecker.isCorrect(q, null)).isFalse();
    }

    @Test
    void trueFalse() {
        Question q = question(QuestionType.TRUE_FALSE, 2, Set.of(0));
        assertThat(AnswerChecker.isCorrect(q, pick(q, 0))).isTrue();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 1))).isFalse();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 0, 1))).isFalse();
    }

    @Test
    void multipleChoiceIsAllOrNothing() {
        Question q = question(QuestionType.MULTIPLE_CHOICE, 5, Set.of(0, 2, 3));
        assertThat(AnswerChecker.isCorrect(q, pick(q, 0, 2, 3))).isTrue();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 0, 2))).as("missing one").isFalse();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 0, 2, 3, 4))).as("one extra").isFalse();
        assertThat(AnswerChecker.isCorrect(q, pick(q, 1, 4))).isFalse();
        assertThat(AnswerChecker.isCorrect(q, Set.of())).isFalse();
    }

    @Test
    void resolveIgnoresOptionsOfOtherQuestions() {
        Question q = question(QuestionType.MULTIPLE_CHOICE, 3, Set.of(0));
        assertThat(AnswerChecker.resolve(q, List.of(1L, 3L, 42L)))
                .extracting(AnswerOption::getId).containsExactlyInAnyOrder(1L, 3L);
        assertThat(AnswerChecker.resolve(q, null)).isEmpty();
    }
}
