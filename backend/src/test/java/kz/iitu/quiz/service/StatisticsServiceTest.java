package kz.iitu.quiz.service;

import kz.iitu.quiz.repository.QuestionRepository;
import kz.iitu.quiz.dto.QuestionAnalysisDto.Difficulty;
import kz.iitu.quiz.dto.LeaderboardRowDto;
import kz.iitu.quiz.entity.Attempt;
import kz.iitu.quiz.entity.Role;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.repository.AttemptAnswerRepository;
import kz.iitu.quiz.repository.AttemptRepository;
import kz.iitu.quiz.repository.QuizRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class StatisticsServiceTest {

    @Mock QuizRepository quizRepository;
    @Mock AttemptRepository attemptRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock QuestionRepository questionRepository;

    private StatisticsService service;

    @BeforeEach
    void setUp() {
        service = new StatisticsService(quizRepository, attemptRepository, attemptAnswerRepository,
                questionRepository, Clock.systemDefaultZone());
    }

    private static User student(long id, String name) {
        User u = new User(name, name + "@quiz.kz", "x", Role.STUDENT);
        u.setId(id);
        return u;
    }

    private static Attempt attempt(User student, int score, long seconds) {
        Attempt a = new Attempt(null, student, LocalDateTime.now());
        a.setScorePercent(score);
        a.setTimeSpentSeconds(seconds);
        a.setFinishedAt(LocalDateTime.now());
        a.setCompleted(true);
        return a;
    }

    @Test
    void difficultyNeedsEnoughAnswers() {
        assertThat(StatisticsService.difficulty(4, 0)).isEqualTo(Difficulty.UNKNOWN);
        assertThat(StatisticsService.difficulty(5, 40)).isEqualTo(Difficulty.HARD);
        assertThat(StatisticsService.difficulty(5, 41)).isEqualTo(Difficulty.NORMAL);
        assertThat(StatisticsService.difficulty(5, 90)).isEqualTo(Difficulty.EASY);
    }

    @Test
    void equalScoreIsRankedByShorterTime() {
        User slow = student(1, "Slow");
        User fast = student(2, "Fast");
        User best = student(3, "Best");

        List<LeaderboardRowDto> rows = service.buildLeaderboard(List.of(
                attempt(slow, 80, 200),
                attempt(fast, 80, 90),
                attempt(best, 100, 300)));

        assertThat(rows).extracting(LeaderboardRowDto::studentName).containsExactly("Best", "Fast", "Slow");
        assertThat(rows).extracting(LeaderboardRowDto::place).containsExactly(1, 2, 3);
    }

    @Test
    void onlyBestAttemptOfEachStudentIsShown() {
        User s = student(1, "Student");
        User other = student(2, "Other");

        List<LeaderboardRowDto> rows = service.buildLeaderboard(List.of(
                attempt(s, 40, 50),
                attempt(s, 90, 120),
                attempt(s, 90, 100),
                attempt(other, 60, 30)));

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).studentName()).isEqualTo("Student");
        assertThat(rows.get(0).bestScore()).isEqualTo(90);
        assertThat(rows.get(0).timeSpentSeconds()).isEqualTo(100);
    }

    @Test
    void emptyLeaderboard() {
        assertThat(service.buildLeaderboard(List.of())).isEmpty();
    }
}
