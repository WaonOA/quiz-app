package kz.iitu.quiz.repository;

import kz.iitu.quiz.entity.LiveSession;
import kz.iitu.quiz.entity.LiveStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LiveSessionRepository extends JpaRepository<LiveSession, Long> {

    boolean existsByQuizId(Long quizId);

    @EntityGraph(attributePaths = {"quiz", "host"})
    @Query("select s from LiveSession s where s.id = :id")
    Optional<LiveSession> findWithDetailsById(@Param("id") Long id);

    boolean existsByPinAndStatusNot(String pin, LiveStatus status);

    Optional<LiveSession> findFirstByPinAndStatusNotOrderByCreatedAtDesc(String pin, LiveStatus status);

    Optional<LiveSession> findFirstByQuizIdAndHostIdAndStatusNotOrderByCreatedAtDesc(Long quizId, Long hostId,
                                                                                    LiveStatus status);
}
