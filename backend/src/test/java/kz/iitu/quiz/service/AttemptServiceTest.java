package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.SubmitResult;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttemptServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final LocalDateTime NOW_LDT = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @Mock AttemptRepository attemptRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock QuizRepository quizRepository;
    @Mock QuestionRepository questionRepository;
    @Mock UserRepository userRepository;

    private AttemptService service;
    private Quiz quiz;
    private Question q1;
    private Question q2;
    private Attempt attempt;

    @BeforeEach
    void setUp() {
        service = new AttemptService(attemptRepository, attemptAnswerRepository, quizRepository,
                questionRepository, userRepository, mock(AssignmentRepository.class), CLOCK);

        quiz = new Quiz();
        quiz.setId(10L);
        quiz.setStatus(QuizStatus.PUBLISHED);
        q1 = question(100L, 0, 30);
        q2 = question(200L, 1, 30);

        User student = new User("Student", "s@quiz.kz", "x", Role.STUDENT);
        student.setId(5L);
        attempt = new Attempt(quiz, student, NOW_LDT.minusSeconds(60));
        attempt.setId(1L);
        attempt.setCurrentQuestionStartedAt(NOW_LDT.minusSeconds(5));
    }

    private static Question question(long id, int order, int seconds) {
        Question q = new Question("Q" + id, seconds, order);
        q.setId(id);
        for (int i = 0; i < 4; i++) {
            AnswerOption o = new AnswerOption("opt" + i, i == 1, i);
            o.setId(id + i);
            q.addOption(o);
        }
        return q;
    }

    @Test
    void scorePercentIsRoundedToInteger() {
        assertThat(AttemptService.scorePercent(2, 3)).isEqualTo(67);
        assertThat(AttemptService.scorePercent(1, 3)).isEqualTo(33);
        assertThat(AttemptService.scorePercent(5, 5)).isEqualTo(100);
        assertThat(AttemptService.scorePercent(0, 4)).isZero();
        assertThat(AttemptService.scorePercent(0, 0)).isZero();
    }

    @Test
    void correctAnswerOnLastQuestionFinishesAttemptWithScore() {
        when(attemptRepository.findWithDetailsById(1L)).thenReturn(Optional.of(attempt));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptAnswerRepository.findAnsweredQuestionIds(1L)).thenReturn(List.of(100L));
        AttemptAnswer first = new AttemptAnswer(q1, Set.of(q1.getOptions().get(0)), null, false);
        AttemptAnswer second = new AttemptAnswer(q2, Set.of(q2.getOptions().get(1)), null, true);
        when(attemptAnswerRepository.findByAttemptIdWithDetails(1L)).thenReturn(List.of(first, second));

        SubmitResult result = service.submitAnswer(10L, 1L, 5L, 200L, List.of(201L), null);

        ArgumentCaptor<AttemptAnswer> saved = ArgumentCaptor.forClass(AttemptAnswer.class);
        verify(attemptAnswerRepository).save(saved.capture());
        assertThat(saved.getValue().isCorrect()).isTrue();
        assertThat(saved.getValue().getSelectedOptions()).extracting(AnswerOption::getId).containsExactly(201L);

        assertThat(result.finished()).isTrue();
        assertThat(attempt.isCompleted()).isTrue();
        assertThat(attempt.getCorrectCount()).isEqualTo(1);
        assertThat(attempt.getIncorrectCount()).isEqualTo(1);
        assertThat(attempt.getScorePercent()).isEqualTo(50);
        assertThat(attempt.getTimeSpentSeconds()).isEqualTo(60);
    }

    @Test
    void answerAfterTimeLimitIsRecordedAsEmptyAndIncorrect() {
        attempt.setCurrentQuestionStartedAt(NOW_LDT.minusSeconds(30 + AttemptService.GRACE_SECONDS + 1));
        when(attemptRepository.findWithDetailsById(1L)).thenReturn(Optional.of(attempt));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptAnswerRepository.findAnsweredQuestionIds(1L)).thenReturn(List.of());

        SubmitResult result = service.submitAnswer(10L, 1L, 5L, 100L, List.of(101L), null); // 101 would be correct

        ArgumentCaptor<AttemptAnswer> saved = ArgumentCaptor.forClass(AttemptAnswer.class);
        verify(attemptAnswerRepository).save(saved.capture());
        assertThat(saved.getValue().getSelectedOptions()).isEmpty();
        assertThat(saved.getValue().isCorrect()).isFalse();
        assertThat(result.finished()).isFalse();
        assertThat(attempt.getCurrentQuestionStartedAt()).isEqualTo(NOW_LDT);
    }

    @Test
    void staleSubmitForNonCurrentQuestionIsIgnored() {
        when(attemptRepository.findWithDetailsById(1L)).thenReturn(Optional.of(attempt));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptAnswerRepository.findAnsweredQuestionIds(1L)).thenReturn(List.of(100L));

        service.submitAnswer(10L, 1L, 5L, 100L, List.of(101L), null);

        verify(attemptAnswerRepository, never()).save(any());
    }

    @Test
    void multipleChoiceAnswerIsCheckedOnTheServer() {
        Question multi = new Question(QuestionType.MULTIPLE_CHOICE, "Pick evens", 30, 0);
        multi.setId(300L);
        for (int i = 0; i < 4; i++) {
            AnswerOption o = new AnswerOption("opt" + i, i % 2 == 0, i);
            o.setId(300L + i);
            multi.addOption(o);
        }
        when(attemptRepository.findWithDetailsById(1L)).thenReturn(Optional.of(attempt));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(multi, q2));
        when(attemptAnswerRepository.findAnsweredQuestionIds(1L)).thenReturn(List.of());

        // 999 belongs to another question and is ignored; 300 + 302 are exactly the correct options.
        service.submitAnswer(10L, 1L, 5L, 300L, List.of(300L, 302L, 999L), null);

        ArgumentCaptor<AttemptAnswer> saved = ArgumentCaptor.forClass(AttemptAnswer.class);
        verify(attemptAnswerRepository).save(saved.capture());
        assertThat(saved.getValue().isCorrect()).isTrue();
        assertThat(saved.getValue().getSelectedOptions()).extracting(AnswerOption::getId)
                .containsExactlyInAnyOrder(300L, 302L);
    }

    @Test
    void cannotAnswerSomeoneElsesAttempt() {
        when(attemptRepository.findWithDetailsById(1L)).thenReturn(Optional.of(attempt));

        assertThatThrownBy(() -> service.submitAnswer(10L, 1L, 999L, 100L, List.of(101L), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void privateQuizRequiresJoinCodeForFirstAttempt() {
        quiz.setPublicQuiz(false);
        quiz.setJoinCode("123456");
        when(quizRepository.findById(10L)).thenReturn(Optional.of(quiz));
        when(attemptRepository.findFirstByQuizIdAndStudentIdAndFinishedAtIsNullOrderByStartedAtDesc(10L, 5L))
                .thenReturn(Optional.empty());
        when(attemptRepository.existsByQuizIdAndStudentId(10L, 5L)).thenReturn(false);

        assertThatThrownBy(() -> service.take(10L, 5L, null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.take(10L, 5L, "000000")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void attemptLimitStopsANewAttempt() {
        quiz.setMaxAttempts(2);
        when(quizRepository.findById(10L)).thenReturn(Optional.of(quiz));
        when(attemptRepository.findFirstByQuizIdAndStudentIdAndFinishedAtIsNullOrderByStartedAtDesc(10L, 5L))
                .thenReturn(Optional.empty());
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptRepository.countByQuizIdAndStudentIdAndLiveFalse(10L, 5L)).thenReturn(2L);

        assertThatThrownBy(() -> service.take(10L, 5L, null))
                .isInstanceOf(kz.iitu.quiz.exception.ConflictException.class)
                .hasMessage("error.quiz.noAttemptsLeft");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void attemptLimitStillLetsTheStudentFinishAnUnfinishedAttempt() {
        quiz.setMaxAttempts(1);
        when(quizRepository.findById(10L)).thenReturn(Optional.of(quiz));
        when(attemptRepository.findFirstByQuizIdAndStudentIdAndFinishedAtIsNullOrderByStartedAtDesc(10L, 5L))
                .thenReturn(Optional.of(attempt));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptAnswerRepository.findAnsweredQuestionIds(1L)).thenReturn(List.of());

        assertThat(service.take(10L, 5L, null).question().questionId()).isEqualTo(100L);
        verify(attemptRepository, never()).countByQuizIdAndStudentIdAndLiveFalse(any(), any());
    }

    @Test
    void shuffledOrderIsStableForOneAttemptAndDiffersBetweenAttempts() {
        quiz.setShuffleQuestions(true);
        List<Question> questions = List.of(q1, q2, question(300L, 2, 30), question(400L, 3, 30), question(500L, 4, 30));

        assertThat(AttemptService.questionOrder(quiz, questions, 7L))
                .isEqualTo(AttemptService.questionOrder(quiz, questions, 7L))
                .containsExactlyInAnyOrderElementsOf(questions);
        Set<List<Question>> orders = new java.util.HashSet<>();
        for (long seed = 1; seed <= 20; seed++) {
            orders.add(AttemptService.questionOrder(quiz, questions, seed));
        }
        assertThat(orders).hasSizeGreaterThan(1);

        quiz.setShuffleQuestions(false);
        assertThat(AttemptService.questionOrder(quiz, questions, 7L)).containsExactlyElementsOf(questions);
    }

    @Test
    void shuffledAnswersAreRelabelledInTheOrderTheyAreShown() {
        quiz.setShuffleQuestions(true);
        when(quizRepository.findById(10L)).thenReturn(Optional.of(quiz));
        when(attemptRepository.findFirstByQuizIdAndStudentIdAndFinishedAtIsNullOrderByStartedAtDesc(10L, 5L))
                .thenReturn(Optional.of(attempt));
        when(questionRepository.findWithOptionsByQuizId(10L)).thenReturn(List.of(q1, q2));
        when(attemptAnswerRepository.findAnsweredQuestionIds(1L)).thenReturn(List.of());

        var shown = service.take(10L, 5L, null).question();
        assertThat(shown.questionId()).isEqualTo(AttemptService.questionOrder(quiz, List.of(q1, q2), 1L).get(0).getId());
        assertThat(shown.options()).extracting(kz.iitu.quiz.dto.OptionView::letter).containsExactly("A", "B", "C", "D");
    }

    @Test
    void shufflingKeepsSlidesBeforeTheQuestionsTheyIntroduce() {
        Quiz quiz = new Quiz();
        quiz.setShuffleQuestions(true);
        java.util.List<Question> questions = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            questions.add(new Question(i % 5 == 0 ? QuestionType.SLIDE : QuestionType.OPEN, "q" + i, 20, i));
        }
        for (long attempt = 1; attempt < 20; attempt++) {
            java.util.List<Question> order = AttemptService.questionOrder(quiz, questions, attempt);
            assertThat(order.get(0)).isSameAs(questions.get(0));
            assertThat(order.get(5)).isSameAs(questions.get(5));
            assertThat(order.subList(1, 5)).containsExactlyInAnyOrderElementsOf(questions.subList(1, 5));
        }
    }
}
