package kz.iitu.quiz.dto.classroom;

import java.time.LocalDateTime;
import java.util.List;

/** A class as its teacher sees it: students and assignments with everyone's results. */
public record ClassroomDetailsDto(Long id, String name, String joinCode, List<Member> students,
                                  List<AssignmentRow> assignments) {

    public record Member(Long id, String fullName, String email) {
    }

    public record AssignmentRow(Long id, Long quizId, String quizTitle, LocalDateTime opensAt, LocalDateTime dueAt,
                                AssignmentStatus status, List<Result> results) {
    }

    /** The best attempt within the period; {@code attemptId} and {@code scorePercent} are null without one. */
    public record Result(Long studentId, String studentName, Long attemptId, Integer scorePercent) {
    }
}
