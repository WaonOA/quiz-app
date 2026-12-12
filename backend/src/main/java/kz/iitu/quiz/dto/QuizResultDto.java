package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuestionType;

import java.util.List;

public record QuizResultDto(Long attemptId,
                            Long quizId,
                            String quizTitle,
                            String categoryCode,
                            String categoryName,
                            int scorePercent,
                            int correctCount,
                            int incorrectCount,
                            long timeSpentSeconds,
                            boolean live,
                            boolean flashcards,
                            List<Item> items) {

    public String timeSpentLabel() {
        return Durations.clock(timeSpentSeconds);
    }

    /** One reviewed question; answers are rendered as "B. Paris" (or a translated True / False), other types fill the texts. */
    public record Item(int number,
                       QuestionType type,
                       String questionText,
                       String imageUrl,
                       List<OptionView> selectedAnswers,
                       List<OptionView> correctAnswers,
                       List<String> givenTexts,
                       List<String> correctTexts,
                       boolean graded,
                       boolean correct,
                       String explanation) {

        public boolean timedOut() {
            return selectedAnswers.isEmpty() && givenTexts.isEmpty();
        }

        public boolean multiple() {
            return type == QuestionType.MULTIPLE_CHOICE;
        }
    }
}
