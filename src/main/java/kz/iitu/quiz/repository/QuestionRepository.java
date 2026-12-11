package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    @Query("""
            select distinct q from Question q
            left join fetch q.options
            where q.quiz.id = :quizId
            order by q.orderIndex
            """)
    List<Question> findWithOptionsByQuizId(@Param("quizId") Long quizId);

    /** Rows: [quizId, questionCount, totalSeconds]. */
    @Query("""
            select q.quiz.id, count(q), coalesce(sum(q.timeLimitSeconds), 0)
            from Question q
            where q.quiz.id in :quizIds
            group by q.quiz.id
            """)
    List<Object[]> summarizeByQuizIds(@Param("quizIds") Collection<Long> quizIds);

    long countByQuizId(Long quizId);
}
