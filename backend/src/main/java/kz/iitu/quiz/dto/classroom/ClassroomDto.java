package kz.iitu.quiz.dto.classroom;

/** A class in a list. {@code joinCode} is sent to its teacher only. */
public record ClassroomDto(Long id, String name, String teacherName, String joinCode, int studentCount) {
}
