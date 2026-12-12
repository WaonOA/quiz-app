package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.classroom.*;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Classes of students and the quizzes assigned to them. */
@Service
@RequiredArgsConstructor
@Transactional
public class ClassroomService {

    private final ClassroomRepository classroomRepository;
    private final AssignmentRepository assignmentRepository;
    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    // ---------------------------------------------------------------- both roles

    /** A teacher's own classes, or the classes a student has joined. */
    @Transactional(readOnly = true)
    public List<ClassroomDto> myClasses(Long userId, Role role) {
        boolean teacher = role == Role.TEACHER;
        List<Classroom> classes = teacher
                ? classroomRepository.findByTeacherIdOrderByName(userId)
                : classroomRepository.findByStudent(userId);
        return classes.stream().map(c -> new ClassroomDto(c.getId(), c.getName(), c.getTeacher().getFullName(),
                teacher ? c.getJoinCode() : null, c.getStudents().size())).toList();
    }

    // ---------------------------------------------------------------- teacher

    public Long create(String name, Long teacherId) {
        return classroomRepository.save(new Classroom(name.trim(), userRepository.getReferenceById(teacherId),
                generateCode(), now())).getId();
    }

    /** Removes the class with its assignments; the students' attempts stay. */
    public void delete(Long classroomId, Long teacherId) {
        Classroom classroom = loadOwn(classroomId, teacherId);
        assignmentRepository.deleteByClassroomId(classroomId);
        classroomRepository.delete(classroom);
    }

    public void removeStudent(Long classroomId, Long studentId, Long teacherId) {
        loadOwn(classroomId, teacherId).getStudents().removeIf(s -> s.getId().equals(studentId));
    }

    @Transactional(readOnly = true)
    public ClassroomDetailsDto details(Long classroomId, Long teacherId) {
        Classroom classroom = loadOwn(classroomId, teacherId);
        List<User> students = classroom.getStudents().stream()
                .sorted(Comparator.comparing(User::getFullName).thenComparing(User::getId)).toList();
        List<Assignment> assignments = assignmentRepository.findByClassroomIdOrderByDueAtDescIdDesc(classroomId);
        List<Attempt> attempts = attempts(assignments, students.stream().map(User::getId).toList());

        List<ClassroomDetailsDto.AssignmentRow> rows = assignments.stream().map(a -> {
            Map<Long, Attempt> best = bestByStudent(a, attempts);
            return new ClassroomDetailsDto.AssignmentRow(a.getId(), a.getQuiz().getId(), a.getQuiz().getTitle(),
                    a.getOpensAt(), a.getDueAt(), period(a, AssignmentStatus.CLOSED),
                    students.stream().map(s -> {
                        Attempt attempt = best.get(s.getId());
                        return new ClassroomDetailsDto.Result(s.getId(), s.getFullName(),
                                attempt == null ? null : attempt.getId(),
                                attempt == null ? null : attempt.getScorePercent());
                    }).toList());
        }).toList();
        return new ClassroomDetailsDto(classroom.getId(), classroom.getName(), classroom.getJoinCode(),
                students.stream().map(s -> new ClassroomDetailsDto.Member(s.getId(), s.getFullName(), s.getEmail()))
                        .toList(), rows);
    }

    public Long assign(Long classroomId, AssignmentRequest request, Long teacherId) {
        Classroom classroom = loadOwn(classroomId, teacherId);
        Quiz quiz = quizRepository.findWithDetailsById(request.quizId())
                .orElseThrow(() -> new FormValidationException("quizId", "validation.assignment.quiz"));
        QuizService.requireAuthor(quiz, teacherId);
        if (!quiz.isPublished()) {
            throw new FormValidationException("quizId", "validation.assignment.notPublished");
        }
        LocalDateTime opensAt = request.opensAt() == null ? now() : request.opensAt();
        if (!request.dueAt().isAfter(opensAt) || !request.dueAt().isAfter(now())) {
            throw new FormValidationException("dueAt", "validation.assignment.period");
        }
        return assignmentRepository.save(new Assignment(classroom, quiz, opensAt, request.dueAt())).getId();
    }

    public void deleteAssignment(Long classroomId, Long assignmentId, Long teacherId) {
        loadOwn(classroomId, teacherId);
        Assignment assignment = assignmentRepository.findById(assignmentId)
                .filter(a -> a.getClassroom().getId().equals(classroomId))
                .orElseThrow(() -> new NotFoundException("error.assignment.notFound"));
        assignmentRepository.delete(assignment);
    }

    // ---------------------------------------------------------------- student

    /** Joining twice is harmless. */
    public void join(String code, Long studentId) {
        String trimmed = code == null ? "" : code.trim();
        if (!JoinCodeGenerator.isValidFormat(trimmed)) {
            throw new NotFoundException("dashboard.join.error.format");
        }
        Classroom classroom = classroomRepository.findByJoinCode(trimmed)
                .orElseThrow(() -> new NotFoundException("error.class.codeNotFound", trimmed));
        if (classroom.getStudents().stream().noneMatch(s -> s.getId().equals(studentId))) {
            classroom.getStudents().add(userRepository.getReferenceById(studentId));
        }
    }

    public void leave(Long classroomId, Long studentId) {
        classroomRepository.findWithStudentsById(classroomId)
                .ifPresent(c -> c.getStudents().removeIf(s -> s.getId().equals(studentId)));
    }

    @Transactional(readOnly = true)
    public List<StudentAssignmentDto> assignmentsOf(Long studentId) {
        List<Assignment> assignments = assignmentRepository.findByStudent(studentId);
        List<Attempt> attempts = attempts(assignments, List.of(studentId));
        return assignments.stream().map(a -> {
            Attempt best = bestByStudent(a, attempts).get(studentId);
            AssignmentStatus period = period(a, AssignmentStatus.MISSED);
            return new StudentAssignmentDto(a.getId(), a.getQuiz().getId(), a.getQuiz().getTitle(),
                    a.getClassroom().getName(), a.getOpensAt(), a.getDueAt(), period == AssignmentStatus.OPEN,
                    best != null ? AssignmentStatus.DONE : period,
                    best == null ? null : best.getId(), best == null ? null : best.getScorePercent());
        }).toList();
    }

    // ---------------------------------------------------------------- helpers

    private List<Attempt> attempts(List<Assignment> assignments, List<Long> studentIds) {
        if (assignments.isEmpty() || studentIds.isEmpty()) {
            return List.of();
        }
        return attemptRepository.findHomework(
                assignments.stream().map(a -> a.getQuiz().getId()).collect(Collectors.toSet()), studentIds);
    }

    private static Map<Long, Attempt> bestByStudent(Assignment assignment, List<Attempt> attempts) {
        return attempts.stream()
                .filter(t -> t.getQuiz().getId().equals(assignment.getQuiz().getId()) && assignment.accepts(t))
                .collect(Collectors.toMap(t -> t.getStudent().getId(), Function.identity(),
                        (a, b) -> StatisticsService.BEST_FIRST.compare(a, b) <= 0 ? a : b));
    }

    private AssignmentStatus period(Assignment a, AssignmentStatus after) {
        LocalDateTime now = now();
        return now.isBefore(a.getOpensAt()) ? AssignmentStatus.UPCOMING
                : now.isAfter(a.getDueAt()) ? after : AssignmentStatus.OPEN;
    }

    private Classroom loadOwn(Long classroomId, Long teacherId) {
        Classroom classroom = classroomRepository.findWithStudentsById(classroomId)
                .orElseThrow(() -> new NotFoundException("error.class.notFound"));
        if (!classroom.getTeacher().getId().equals(teacherId)) {
            throw new AccessDeniedException("error.class.notYours");
        }
        return classroom;
    }

    private String generateCode() {
        for (int i = 0; i < JoinCodeGenerator.MAX_TRIES; i++) {
            String code = String.format("%06d", random.nextInt(1_000_000));
            if (!classroomRepository.existsByJoinCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique class code");
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
