package kz.iitu.quiz.repository;

import org.springframework.data.domain.Pageable;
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

    /**
     * The question bank of a teacher: own questions and those of published public quizzes.
     * {@code search} is a lower-case LIKE pattern on the question text.
     */
    @Query("""
            select q from Question q
            join fetch q.quiz z
            join fetch z.author a
            where (a.id = :teacherId or (:own = false and z.status = kz.iitu.quiz.entity.QuizStatus.PUBLISHED
                                         and z.publicQuiz = true))
              and lower(q.text) like :search
            order by q.id desc
            """)
    List<Question> findBank(@Param("teacherId") Long teacherId, @Param("own") boolean own,
                            @Param("search") String search, Pageable pageable);
}
