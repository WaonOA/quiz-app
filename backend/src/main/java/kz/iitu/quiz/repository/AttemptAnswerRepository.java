package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.AttemptAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface AttemptAnswerRepository extends JpaRepository<AttemptAnswer, Long> {

    @Query("""
            select distinct aa from AttemptAnswer aa
            join fetch aa.question q
            left join fetch aa.selectedOptions
            where aa.attempt.id = :attemptId
            order by q.orderIndex
            """)
    List<AttemptAnswer> findByAttemptIdWithDetails(@Param("attemptId") Long attemptId);

    @Query("select aa.question.id from AttemptAnswer aa where aa.attempt.id = :attemptId")
    List<Long> findAnsweredQuestionIds(@Param("attemptId") Long attemptId);

    boolean existsByQuestionIdIn(Collection<Long> questionIds);

    @Query("select distinct aa.question.id from AttemptAnswer aa where aa.question.id in :questionIds")
    List<Long> findAnsweredQuestionIds(@Param("questionIds") Collection<Long> questionIds);

    /** Rows: [questionId, questionText, questionType, correctAnswers, totalAnswers], hardest first. */
    @Query("""
            select q.id, q.text, q.type,
                   sum(case when aa.correct = true then 1 else 0 end),
                   count(aa)
            from AttemptAnswer aa
            join aa.question q
            join aa.attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
              and q.type not in (kz.iitu.quiz.entity.QuestionType.OPEN, kz.iitu.quiz.entity.QuestionType.POLL,
                                 kz.iitu.quiz.entity.QuestionType.SLIDE)
            group by q.id, q.text, q.type
            order by sum(case when aa.correct = true then 1 else 0 end) * 1.0 / count(aa) asc, q.id asc
            """)
    List<Object[]> questionCorrectness(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    /** The student's mistakes in completed attempts and Live games, rows: [questionId, time of the last one]. */
    @Query("""
            select q.id, max(a.finishedAt)
            from AttemptAnswer aa
            join aa.question q
            join aa.attempt a
            where a.student.id = :studentId and a.completed = true and aa.correct = false
              and q.type not in (kz.iitu.quiz.entity.QuestionType.OPEN, kz.iitu.quiz.entity.QuestionType.POLL,
                                 kz.iitu.quiz.entity.QuestionType.SLIDE)
            group by q.id
            order by max(a.finishedAt), q.id
            """)
    List<Object[]> lastMistakes(@Param("studentId") Long studentId);

    /** Rows: [optionId, how often it was picked]. */
    @Query("""
            select o.id, count(aa)
            from AttemptAnswer aa
            join aa.selectedOptions o
            join aa.attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
            group by o.id
            """)
    List<Object[]> optionCounts(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    /** Rows: [questionId, wrong text answer, how often it was given]. */
    @Query("""
            select aa.question.id, aa.textAnswer, count(aa)
            from AttemptAnswer aa
            join aa.attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
              and aa.correct = false and aa.textAnswer is not null
              and aa.question.type <> kz.iitu.quiz.entity.QuestionType.OPEN
            group by aa.question.id, aa.textAnswer
            """)
    List<Object[]> wrongTexts(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);

    /** Rows: [questionId, how many gave no answer]. */
    @Query("""
            select aa.question.id, count(aa)
            from AttemptAnswer aa
            join aa.attempt a
            where a.quiz.id = :quizId and a.completed = true and a.startedAt >= :from
              and aa.textAnswer is null and aa.selectedOptions is empty
            group by aa.question.id
            """)
    List<Object[]> skippedCounts(@Param("quizId") Long quizId, @Param("from") LocalDateTime from);
}
