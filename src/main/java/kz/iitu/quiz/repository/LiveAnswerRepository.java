package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.LiveAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface LiveAnswerRepository extends JpaRepository<LiveAnswer, Long> {

    boolean existsByParticipantIdAndQuestionId(Long participantId, Long questionId);

    @Query("""
            select count(a) from LiveAnswer a
            where a.participant.session.id = :sessionId and a.question.id = :questionId
            """)
    long countForQuestion(@Param("sessionId") Long sessionId, @Param("questionId") Long questionId);

    @Query("""
            select distinct a from LiveAnswer a
            join fetch a.participant p
            left join fetch a.selectedOptions
            where p.session.id = :sessionId and a.question.id = :questionId
            """)
    List<LiveAnswer> findForQuestion(@Param("sessionId") Long sessionId, @Param("questionId") Long questionId);

    @Query("""
            select distinct a from LiveAnswer a
            join fetch a.participant p
            left join fetch a.selectedOptions
            where p.session.id = :sessionId
            """)
    List<LiveAnswer> findAllInSession(@Param("sessionId") Long sessionId);

    boolean existsByQuestionIdIn(Collection<Long> questionIds);

    @Query("select distinct a.question.id from LiveAnswer a where a.question.id in :questionIds")
    List<Long> findAnsweredQuestionIds(@Param("questionIds") Collection<Long> questionIds);
}
