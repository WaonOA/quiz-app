package kz.iitu.quiz.dto;

import kz.iitu.quiz.dto.cardset.CardSetDto;
import kz.iitu.quiz.entity.Role;

import java.time.LocalDateTime;
import java.util.List;

/** What anyone signed in sees about a user: no e-mail, only published public quizzes and public card sets. */
public record UserProfileDto(Long id, String fullName, Role role, String avatar, String avatarImage, String status,
                             String bio, String cover, LocalDateTime memberSince, List<QuizCardDto> quizzes,
                             List<CardSetDto> cardSets) {
}
