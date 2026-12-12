package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

import java.util.List;

public record TakeQuestionDto(Long attemptId,
                              Long quizId,
                              String quizTitle,
                              Long questionId,
                              int number,
                              int total,
                              QuestionType type,
                              String text,
                              String body,
                              String imageUrl,
                              List<OptionView> options,
                              List<String> matches,
                              int timeLimitSeconds,
                              long remainingSeconds) {

    public boolean last() {
        return number == total;
    }

    public boolean multiple() {
        return type == QuestionType.MULTIPLE_CHOICE;
    }

    public boolean trueFalse() {
        return type == QuestionType.TRUE_FALSE;
    }

    public int progressPercent() {
        return total == 0 ? 0 : (int) Math.round(number * 100.0 / total);
    }
}
