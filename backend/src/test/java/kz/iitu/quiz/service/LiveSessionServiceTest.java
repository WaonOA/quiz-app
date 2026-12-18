package kz.iitu.quiz.service;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.live.AwayMessage;
import kz.iitu.quiz.dto.live.RevealMessage;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.LiveException;
import kz.iitu.quiz.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.support.TransactionOperations;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LiveSessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    @Mock LiveSessionRepository sessionRepository;
    @Mock LiveParticipantRepository participantRepository;
    @Mock LiveAnswerRepository answerRepository;
    @Mock QuizRepository quizRepository;
    @Mock QuestionRepository questionRepository;
    @Mock UserRepository userRepository;
    @Mock AttemptRepository attemptRepository;
    @Mock LiveMessenger messenger;
    @Mock TaskScheduler scheduler;

    private LiveSessionService service;
    private LiveSession session;
    private Question question;
    private LiveParticipant participant;
    private AppUserDetails student;
    private AppUserDetails teacher;

    @BeforeEach
    void setUp() {
        service = new LiveSessionService(sessionRepository, participantRepository, answerRepository, quizRepository,
                questionRepository, userRepository, attemptRepository, messenger, scheduler,
                TransactionOperations.withoutTransaction(), Clock.fixed(NOW, ZoneOffset.UTC));

        User teacherUser = new User("Teacher", "t@quiz.kz", "x", Role.TEACHER);
        teacherUser.setId(1L);
        User studentUser = new User("Student One", "s@quiz.kz", "x", Role.STUDENT);
        studentUser.setId(2L);
        teacher = new AppUserDetails(teacherUser);
        student = new AppUserDetails(studentUser);

        Quiz quiz = new Quiz();
        quiz.setId(10L);
        quiz.setTitle("Live quiz");
        quiz.setStatus(QuizStatus.PUBLISHED);

        question = new Question(QuestionType.SINGLE_CHOICE, "2 + 2?", 20, 0);
        question.setId(100L);
        for (int i = 0; i < 4; i++) {
            AnswerOption o = new AnswerOption("o" + i, i == 1, i);
            o.setId(101L + i); // 102 is correct
            question.addOption(o);
        }

        session = new LiveSession(quiz, teacherUser, "123456", LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        session.setId(7L);
        session.setStatus(LiveStatus.QUESTION);
        session.setCurrentQuestionIndex(0);
        session.setQuestionStartedAt(NOW.minusSeconds(5));

        participant = new LiveParticipant(session, studentUser, "Student One", LocalDateTime.now(), 0);
        participant.setId(50L);

        when(sessionRepository.findWithDetailsById(7L)).thenReturn(Optional.of(session));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(question));
        when(participantRepository.findBySessionIdAndStudentId(7L, 2L)).thenReturn(Optional.of(participant));
        when(participantRepository.findBySessionIdWithStudent(7L)).thenReturn(List.of(participant));
        when(answerRepository.countForQuestion(7L, 100L)).thenReturn(1L);
        when(participantRepository.countEligible(7L, 0)).thenReturn(2L); // someone else hasn't answered yet
    }

    // ---------------------------------------------------------------- points formula

    @Test
    void pointsGoFrom1000ForInstantAnswerTo500AtTheEnd() {
        assertThat(LiveSessionService.points(0, 20_000)).isEqualTo(1000);
        assertThat(LiveSessionService.points(10_000, 20_000)).isEqualTo(750);
        assertThat(LiveSessionService.points(19_999, 20_000)).isEqualTo(500);
        assertThat(LiveSessionService.points(20_000, 20_000)).isEqualTo(500);
        assertThat(LiveSessionService.points(30_000, 20_000)).as("clamped").isEqualTo(500);
    }

    // ---------------------------------------------------------------- answers

    @Test
    void correctAnswerScoresByServerMeasuredTime() {
        service.answer(7L, student, 100L, List.of(102L), null);

        ArgumentCaptor<LiveAnswer> saved = ArgumentCaptor.forClass(LiveAnswer.class);
        verify(answerRepository).save(saved.capture());
        assertThat(saved.getValue().isCorrect()).isTrue();
        assertThat(saved.getValue().getResponseTimeMs()).isEqualTo(5_000);
        assertThat(saved.getValue().getPointsAwarded()).isEqualTo(875); // 1000 * (1 - 0.5 * 5/20)
        assertThat(participant.getScore()).isEqualTo(875);
        verify(messenger).toUser(eq("s@quiz.kz"), eq("answer-ack"), any());
        verify(messenger).broadcast(eq(7L), eq("progress"), any());
        assertThat(session.getStatus()).isEqualTo(LiveStatus.QUESTION);
    }

    @Test
    void wrongAnswerScoresZero() {
        service.answer(7L, student, 100L, List.of(101L), null);

        ArgumentCaptor<LiveAnswer> saved = ArgumentCaptor.forClass(LiveAnswer.class);
        verify(answerRepository).save(saved.capture());
        assertThat(saved.getValue().isCorrect()).isFalse();
        assertThat(saved.getValue().getPointsAwarded()).isZero();
        assertThat(participant.getScore()).isZero();
    }

    @Test
    void secondAnswerToTheSameQuestionIsRejected() {
        when(answerRepository.existsByParticipantIdAndQuestionId(50L, 100L)).thenReturn(true);

        assertThatThrownBy(() -> service.answer(7L, student, 100L, List.of(102L), null))
                .isInstanceOf(LiveException.class).hasMessage("live.error.alreadyAnswered");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void answerAfterTheTimerIsRejected() {
        session.setQuestionStartedAt(NOW.minusSeconds(21)); // limit 20 s + 0.5 s grace

        assertThatThrownBy(() -> service.answer(7L, student, 100L, List.of(102L), null))
                .isInstanceOf(LiveException.class).hasMessage("live.error.timeUp");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void answerOutsideQuestionStateIsRejected() {
        session.setStatus(LiveStatus.REVEAL);

        assertThatThrownBy(() -> service.answer(7L, student, 100L, List.of(102L), null))
                .isInstanceOf(LiveException.class);
        verify(answerRepository, never()).save(any());
    }

    @Test
    void lastAnswerRevealsImmediately() {
        when(participantRepository.countEligible(7L, 0)).thenReturn(1L);
        when(answerRepository.findForQuestion(7L, 100L)).thenAnswer(inv -> List.of(
                new LiveAnswer(participant, question, java.util.Set.of(question.getOptions().get(1)), null, true, 5000, 875)));

        service.answer(7L, student, 100L, List.of(102L), null);

        assertThat(session.getStatus()).isEqualTo(LiveStatus.REVEAL);
        ArgumentCaptor<Object> reveal = ArgumentCaptor.forClass(Object.class);
        verify(messenger).broadcast(eq(7L), eq("reveal"), reveal.capture());
        RevealMessage message = (RevealMessage) reveal.getValue();
        assertThat(message.correctOptionIds()).containsExactly(102L);
        assertThat(message.leaderboard()).hasSize(1);
        assertThat(message.leaderboard().get(0).score()).isEqualTo(875);
        verify(messenger).toUser(eq("s@quiz.kz"), eq("result"), any());
    }

    // ---------------------------------------------------------------- self-paced game

    @Test
    void atOwnPaceAnAnswerIsRevealedOnlyToItsAuthorAndLeadsToTheNextQuestion() {
        Question second = new Question(QuestionType.OPEN, "Why?", 20, 1);
        second.setId(200L);
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(question, second));
        session.setStatus(LiveStatus.LOBBY);
        service.startGame(7L, 1L, true, false);
        verify(messenger).toUser(eq("s@quiz.kz"), eq("question"), any());

        service.advance(7L, student); // the question is still open: ignored
        assertThat(participant.getCurrentIndex()).isZero();

        service.answer(7L, student, 100L, List.of(102L), null);
        assertThat(participant.getScore()).isEqualTo(1000);
        verify(messenger).toUser(eq("s@quiz.kz"), eq("reveal"), any());
        verify(messenger).toUser(eq("s@quiz.kz"), eq("result"), any());
        verify(messenger, never()).broadcast(eq(7L), eq("reveal"), any());
        assertThatThrownBy(() -> service.answer(7L, student, 100L, List.of(102L), null))
                .isInstanceOf(LiveException.class).hasMessage("live.error.answersClosed");

        service.advance(7L, student);
        assertThat(participant.getCurrentIndex()).isEqualTo(1);
        assertThat(session.getStatus()).isEqualTo(LiveStatus.QUESTION);
    }

    @Test
    void atOwnPaceAnOverdueQuestionIsClosedWithoutPoints() {
        session.setSelfPaced(true);
        participant.setCurrentIndex(0);
        participant.setQuestionStartedAt(NOW.minusSeconds(20));

        service.advance(7L, student);
        assertThat(participant.isQuestionClosed()).isTrue();
        assertThat(participant.getScore()).isZero();

        service.advance(7L, student); // the only question: the player is done
        assertThat(participant.getCurrentIndex()).isEqualTo(1);
        ArgumentCaptor<Object> state = ArgumentCaptor.forClass(Object.class);
        verify(messenger).toUser(eq("s@quiz.kz"), eq("state"), state.capture());
        assertThat(((kz.iitu.quiz.dto.live.LiveState) state.getValue()).status()).isEqualTo("DONE");
    }

    @Test
    void atOwnPaceQuestionsNotReachedCountAsUnanswered() {
        Question second = new Question(QuestionType.SINGLE_CHOICE, "3 + 3?", 20, 1);
        second.setId(200L);
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(question, second));
        session.setSelfPaced(true);
        participant.setCurrentIndex(0);
        participant.setQuestionClosed(true);
        when(answerRepository.findAllInSession(7L)).thenReturn(List.of(
                new LiveAnswer(participant, question, java.util.Set.of(question.getOptions().get(1)), null, true, 5000, 875)));

        service.end(7L, 1L);

        ArgumentCaptor<Attempt> attempt = ArgumentCaptor.forClass(Attempt.class);
        verify(attemptRepository).save(attempt.capture());
        assertThat(attempt.getValue().getScorePercent()).isEqualTo(50);
        assertThat(attempt.getValue().getTimeSpentSeconds()).isEqualTo(5);
    }

    // ---------------------------------------------------------------- bonuses

    @Test
    void streakBonusGrowsToItsMaximum() {
        assertThat(java.util.stream.IntStream.of(0, 1, 2, 3, 5, 9).map(LiveSessionService::streakBonus).toArray())
                .containsExactly(0, 0, 50, 100, 200, 200);
    }

    @Test
    void doublePointsAndTheStreakAreAddedAndABoosterWorksOnce() {
        session.setBonuses(true);
        participant.setStreak(2);
        service.boost(7L, student, kz.iitu.quiz.dto.live.Boost.DOUBLE);
        assertThatThrownBy(() -> service.boost(7L, student, kz.iitu.quiz.dto.live.Boost.DOUBLE))
                .isInstanceOf(LiveException.class).hasMessage("live.error.boostUnavailable");

        service.answer(7L, student, 100L, List.of(102L), null);
        assertThat(participant.getScore()).isEqualTo(875 * 2 + 100);
        assertThat(participant.getStreak()).isEqualTo(3);
    }

    @Test
    void fiftyHidesOnlyWrongOptions() {
        session.setBonuses(true);
        service.boost(7L, student, kz.iitu.quiz.dto.live.Boost.FIFTY);
        ArgumentCaptor<Object> sent = ArgumentCaptor.forClass(Object.class);
        verify(messenger).toUser(eq("s@quiz.kz"), eq("boosts"), sent.capture());
        assertThat(((kz.iitu.quiz.dto.live.BoostState) sent.getValue()).hiddenOptionIds())
                .hasSize(2).doesNotContain(102L);
    }

    @Test
    void withoutBonusesThereAreNoBoostersAndNoStreakPoints() {
        participant.setStreak(4);
        assertThatThrownBy(() -> service.boost(7L, student, kz.iitu.quiz.dto.live.Boost.DOUBLE))
                .isInstanceOf(LiveException.class);
        service.answer(7L, student, 100L, List.of(102L), null);
        assertThat(participant.getScore()).isEqualTo(875);
    }

    // ---------------------------------------------------------------- slides

    @Test
    void theHostMovesOnFromASlideWithoutARevealAndItIsNotScored() {
        Question slide = new Question(QuestionType.SLIDE, "Rules", 20, 0);
        slide.setId(90L);
        slide.setExplanation("Read this");
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(slide, question));

        assertThatThrownBy(() -> service.answer(7L, student, 90L, null, List.of("ok"))).isInstanceOf(LiveException.class);
        assertThatThrownBy(() -> service.revealNow(7L, 1L)).isInstanceOf(LiveException.class);
        service.next(7L, 1L);
        assertThat(session.getCurrentQuestionIndex()).isEqualTo(1);

        when(answerRepository.findAllInSession(7L)).thenReturn(List.of());
        service.end(7L, 1L);
        ArgumentCaptor<Attempt> attempt = ArgumentCaptor.forClass(Attempt.class);
        verify(attemptRepository).save(attempt.capture());
        assertThat(attempt.getValue().getAnswers()).hasSize(1);
    }

    // ---------------------------------------------------------------- leaving the page

    @Test
    void leavingThePageDuringTheGameIsCountedShownToTheHostAndKeptInTheAttempt() {
        service.leftPage(7L, student);
        service.leftPage(7L, student);

        assertThat(participant.getLeftPageCount()).isEqualTo(2);
        ArgumentCaptor<Object> away = ArgumentCaptor.forClass(Object.class);
        verify(messenger, org.mockito.Mockito.times(2)).broadcast(eq(7L), eq("away"), away.capture());
        assertThat(away.getValue()).isEqualTo(new AwayMessage(List.of(new AwayMessage.Entry(50L, "Student One", 2))));

        service.end(7L, 1L);
        ArgumentCaptor<Attempt> attempt = ArgumentCaptor.forClass(Attempt.class);
        verify(attemptRepository).save(attempt.capture());
        assertThat(attempt.getValue().getLeftPageCount()).isEqualTo(2);
    }

    @Test
    void leavingThePageIsNotCountedInTheLobbyAfterTheGameOrForTheHost() {
        session.setStatus(LiveStatus.LOBBY);
        service.leftPage(7L, student);
        session.setStatus(LiveStatus.FINISHED);
        service.leftPage(7L, student);
        session.setStatus(LiveStatus.QUESTION);
        service.leftPage(7L, teacher);

        assertThat(participant.getLeftPageCount()).isZero();
        verify(messenger, never()).broadcast(eq(7L), eq("away"), any());
    }

    // ---------------------------------------------------------------- roles

    @Test
    void studentCannotControlTheSession() {
        session.setStatus(LiveStatus.REVEAL);

        assertThatThrownBy(() -> service.next(7L, student.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.end(7L, student.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.revealNow(7L, student.getId())).isInstanceOf(AccessDeniedException.class);
        assertThat(session.getStatus()).isEqualTo(LiveStatus.REVEAL);
    }

    @Test
    void teacherCannotAnswer() {
        assertThatThrownBy(() -> service.answer(7L, teacher, 100L, List.of(102L), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void cannotJoinFinishedSession() {
        session.setStatus(LiveStatus.FINISHED);
        when(participantRepository.findBySessionIdAndStudentId(7L, 2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.join(7L, student)).isInstanceOf(LiveException.class);
        verify(participantRepository, never()).save(any());
    }

    // ---------------------------------------------------------------- leaderboard

    @Test
    void leaderboardIsSortedByScoreThenByJoinTime() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 1, 10, 0);
        LiveParticipant a = participant("A", 500, t.plusSeconds(3), 1L);
        LiveParticipant b = participant("B", 900, t.plusSeconds(5), 2L);
        LiveParticipant c = participant("C", 500, t.plusSeconds(1), 3L);
        LiveParticipant d = participant("D", 0, t, 4L);

        assertThat(LiveSessionService.rank(List.of(a, b, c, d)))
                .extracting(LiveParticipant::getNickname).containsExactly("B", "C", "A", "D");
    }

    private LiveParticipant participant(String name, int score, LocalDateTime joined, long id) {
        LiveParticipant p = new LiveParticipant(session, null, name, joined, 0);
        p.setId(id);
        p.setScore(score);
        return p;
    }
}
