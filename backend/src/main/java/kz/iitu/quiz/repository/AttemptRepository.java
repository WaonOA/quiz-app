package kz.iitu.quiz.repository;

import java.util.Collection;
import kz.iitu.quiz.entity.Attempt;
import kz.iitu.quiz.entity.QuizStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    Optional<Attempt> findFirstByQuizIdAndStudentIdAndFinishedAtIsNullOrderByStartedAtDesc(Long quizId, Long studentId);

    boolean existsByQuizIdAndStudentId(Long quizId, Long studentId);

    boolean existsByQuizId(Long quizId);

    /** One more leave of the page, counted only while the attempt runs; in one statement, so none is lost. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Attempt a set a.leftPageCount = a.leftPageCount + 1 where a.id = :id and a.finishedAt is null")
    int countLeftPage(@Param("id") Long attemptId);

    @Query("select a.leftPageCount from Attempt a where a.id = :id")
    int leftPageCount(@Param("id") Long attemptId);

    /** Rows [quizId, finished attempts] of public quizzes with the given status, the most finished first. */
    @Query("""
            select a.quiz.id, count(a) from Attempt a
            where a.completed = true and a.quiz.status = :status and a.quiz.publicQuiz = true
            group by a.quiz.id
            order by count(a) desc, a.quiz.id desc
            """)
    List<Object[]> countFinishedByPublicQuiz(@Param("status") QuizStatus status, Pageable pageable);

    long countByQuizIdAndStudentIdAndLiveFalse(Long quizId, Long studentId);

    @EntityGraph(attributePaths = {"quiz", "quiz.category", "student"})
    @Query("select a from Attempt a where a.id = :id")
    Optional<Attempt> findWithDetailsById(@Param("id") Long id);

    @Query("""
            select a from Attempt a
            join fetch a.quiz q
            join fetch q.category
            where a.student.id = :studentId and a.completed = true
              and a.finishedAt >= :from
              and lower(q.title) like :titlePattern
            order by a.finishedAt desc
            """)
    List<Attempt> findCompletedByStudent(@Param("studentId") Long studentId,
                                         @Param("from") LocalDateTime from,
                                         @Param("titlePattern") String titlePattern);

    @Query("""
            select a from Attempt a
            join fetch a.student
            where a.quiz.id = :quizId and a.startedAt >= :from
            order by a.startedAt desc, a.id desc
            """)
    List<Attempt> findForQuiz(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    /** Completed attempts that may count for assignments; Live games do not. */
    @Query("""
            select a from Attempt a
            join fetch a.student
            where a.quiz.id in :quizIds and a.student.id in :studentIds and a.completed = true and a.live = false
            """)
    List<Attempt> findHomework(@Param("quizIds") Collection<Long> quizIds,
                               @Param("studentIds") Collection<Long> studentIds);

    // ---- statistics aggregates ----

    @Query("""
            select avg(a.scorePercent) from Attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
            """)
    Double averageScore(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    @Query("select count(a) from Attempt a where a.quiz.id = :quizId and a.startedAt >= :from")
    long countStarted(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    @Query("""
            select count(a) from Attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
            """)
    long countCompleted(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    /** Single row: counts of completed attempts in buckets 0–20, 21–40, 41–60, 61–80, 81–100. */
    @Query("""
            select
              coalesce(sum(case when a.scorePercent <= 20 then 1 else 0 end), 0),
              coalesce(sum(case when a.scorePercent between 21 and 40 then 1 else 0 end), 0),
              coalesce(sum(case when a.scorePercent between 41 and 60 then 1 else 0 end), 0),
              coalesce(sum(case when a.scorePercent between 61 and 80 then 1 else 0 end), 0),
              coalesce(sum(case when a.scorePercent >= 81 then 1 else 0 end), 0)
            from Attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
            """)
    List<Object[]> scoreDistribution(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    @Query("""
            select a from Attempt a
            join fetch a.student
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
            """)
    List<Attempt> findCompletedForQuiz(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);
}
