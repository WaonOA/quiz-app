package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.LiveParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LiveParticipantRepository extends JpaRepository<LiveParticipant, Long> {

    Optional<LiveParticipant> findBySessionIdAndStudentId(Long sessionId, Long studentId);

    @Query("""
            select p from LiveParticipant p join fetch p.student
            where p.session.id = :sessionId
            order by p.joinedAt, p.id
            """)
    List<LiveParticipant> findBySessionIdWithStudent(@Param("sessionId") Long sessionId);

    @Query("""
            select count(p) from LiveParticipant p
            where p.session.id = :sessionId and p.firstQuestionIndex <= :questionIndex
            """)
    long countEligible(@Param("sessionId") Long sessionId, @Param("questionIndex") int questionIndex);
}
