package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.Assignment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    @EntityGraph(attributePaths = "quiz")
    List<Assignment> findByClassroomIdOrderByDueAtDescIdDesc(Long classroomId);

    @Query("""
            select a from Assignment a
            join fetch a.quiz
            join fetch a.classroom c
            where exists (select 1 from c.students s where s.id = :studentId)
            order by a.dueAt, a.id
            """)
    List<Assignment> findByStudent(@Param("studentId") Long studentId);

    /** Lets the students of a class take a private quiz without its code while the assignment is open. */
    @Query("""
            select count(a) > 0 from Assignment a
            join a.classroom c
            join c.students s
            where a.quiz.id = :quizId and s.id = :studentId and a.opensAt <= :now and a.dueAt >= :now
            """)
    boolean isOpenFor(@Param("quizId") Long quizId, @Param("studentId") Long studentId,
                      @Param("now") LocalDateTime now);

    void deleteByClassroomId(Long classroomId);

    void deleteByQuizId(Long quizId);
}
