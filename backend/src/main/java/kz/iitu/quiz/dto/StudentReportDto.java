package kz.iitu.quiz.dto;

import java.time.LocalDateTime;

/** A student's completed attempt as the quiz author sees it; {@code leftPageCount}: leaves of the page during it. */
public record StudentReportDto(Long studentId, String studentName, LocalDateTime finishedAt, int leftPageCount,
                               QuizResultDto result) {
}
