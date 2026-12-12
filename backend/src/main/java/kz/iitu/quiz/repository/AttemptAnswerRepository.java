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
}
