package kz.iitu.quiz.dto;

import java.time.LocalDateTime;

/** A student's completed attempt as the quiz author sees it. */
public record StudentReportDto(Long studentId, String studentName, LocalDateTime finishedAt, QuizResultDto result) {
}
