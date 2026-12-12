package kz.iitu.quiz.dto.classroom;

import java.time.LocalDateTime;

/** An assignment as the student sees it, with the best result so far. */
public record StudentAssignmentDto(Long id, Long quizId, String quizTitle, String classroomName,
                                   LocalDateTime opensAt, LocalDateTime dueAt, boolean open,
                                   AssignmentStatus status, Long attemptId, Integer scorePercent) {
}
