package kz.iitu.quiz.dto;

import kz.iitu.quiz.dto.cardset.CardSetDto;
import kz.iitu.quiz.dto.classroom.ClassroomDto;

import java.util.List;

/**
 * What a search over the site found: the user's own things first, then the public ones.
 * {@code myQuizIds}: which of the quizzes the user wrote.
 */
public record SearchResultDto(List<QuizCardDto> quizzes, List<Long> myQuizIds, List<CardSetDto> cardSets,
                              List<ClassroomDto> classes) {

    public static SearchResultDto empty() {
        return new SearchResultDto(List.of(), List.of(), List.of(), List.of());
    }
}
