package kz.iitu.quiz.dto;

import kz.iitu.quiz.entity.QuizStatus;

public record QuizCardDto(Long id,
                          String title,
                          String description,
                          String categoryCode,
                          String categoryName,
                          Long authorId,
                          String authorName,
                          long questionCount,
                          long durationSeconds,
                          QuizStatus status,
                          boolean publicQuiz,
                          String joinCode,
                          boolean flashcards) {

    public boolean published() {
        return status == QuizStatus.PUBLISHED;
    }
}
