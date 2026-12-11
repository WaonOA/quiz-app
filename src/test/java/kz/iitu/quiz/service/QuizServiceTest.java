package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.AnswerOptionForm;
import kz.iitu.quiz.dto.QuestionForm;
import kz.iitu.quiz.dto.QuizForm;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class QuizServiceTest {

    @Mock QuizRepository quizRepository;
    @Mock QuestionRepository questionRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock UserRepository userRepository;
    @Mock AttemptAnswerRepository attemptAnswerRepository;
    @Mock LiveAnswerRepository liveAnswerRepository;
    @Mock JoinCodeGenerator joinCodeGenerator;
    @Mock FileStorageService fileStorageService;
    @InjectMocks QuizService service;

    private User teacher;
    private Category math;

    @BeforeEach
    void setUp() {
        teacher = new User("Teacher", "t@quiz.kz", "x", Role.TEACHER);
        teacher.setId(1L);
        math = new Category("Math");
        math.setId(3L);
    }

    private static QuizForm form(int questions) {
        QuizForm form = new QuizForm();
        form.setTitle("Algebra");
        form.setDescription("Basics");
        form.setCategoryId(3L);
        for (int i = 0; i < questions; i++) {
            QuestionForm q = new QuestionForm();
            q.setText("Question " + i);
            q.setTimeLimitSeconds(30);
            q.setCorrectIndex(2);
            for (int j = 0; j < 4; j++) {
                q.getOptions().add(new AnswerOptionForm(null, "Answer " + j));
            }
            form.getQuestions().add(q);
        }
        return form;
    }

    private void stubSave() {
        when(quizRepository.save(any(Quiz.class))).thenAnswer(inv -> {
            Quiz q = inv.getArgument(0);
            q.setId(77L);
            return q;
        });
    }

    @Test
    void publishingQuizWithoutQuestionsIsRejected() {
        assertThatThrownBy(() -> service.saveQuiz(null, form(0), 1L, true))
                .isInstanceOf(FormValidationException.class)
                .hasMessageContaining("validation.publish.questions");
        verify(quizRepository, never()).save(any());
    }

    @Test
    void publishingRequiresDescription() {
        QuizForm form = form(1);
        form.setDescription("  ");
        assertThatThrownBy(() -> service.saveQuiz(null, form, 1L, true))
                .isInstanceOf(FormValidationException.class)
                .hasMessageContaining("validation.publish.description");
    }

    @Test
    void draftWithoutQuestionsCanBeSavedAndGetsJoinCode() {
        when(userRepository.getReferenceById(1L)).thenReturn(teacher);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(math));
        when(joinCodeGenerator.generate()).thenReturn("123456");
        stubSave();

        Long id = service.saveQuiz(null, form(0), 1L, false);

        ArgumentCaptor<Quiz> captor = ArgumentCaptor.forClass(Quiz.class);
        verify(quizRepository).save(captor.capture());
        assertThat(id).isEqualTo(77L);
        assertThat(captor.getValue().getStatus()).isEqualTo(QuizStatus.DRAFT);
        assertThat(captor.getValue().getJoinCode()).isEqualTo("123456");
    }

    @Test
    void publishBuildsQuestionsWithExactlyOneCorrectOption() {
        when(userRepository.getReferenceById(1L)).thenReturn(teacher);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(math));
        when(joinCodeGenerator.generate()).thenReturn("654321");
        stubSave();

        service.saveQuiz(null, form(2), 1L, true);

        ArgumentCaptor<Quiz> captor = ArgumentCaptor.forClass(Quiz.class);
        verify(quizRepository).save(captor.capture());
        Quiz quiz = captor.getValue();
        assertThat(quiz.getStatus()).isEqualTo(QuizStatus.PUBLISHED);
        assertThat(quiz.getQuestions()).hasSize(2);
        quiz.getQuestions().forEach(q -> {
            assertThat(q.getOptions()).hasSize(4);
            assertThat(q.getOptions().stream().filter(AnswerOption::isCorrect)).hasSize(1);
            assertThat(q.getOptions().get(2).isCorrect()).isTrue();
        });
    }

    @Test
    void questionWithoutCorrectAnswerIsRejected() {
        QuizForm form = form(1);
        form.getQuestions().get(0).setCorrectIndex(null);
        assertThatThrownBy(() -> service.saveQuiz(null, form, 1L, false))
                .isInstanceOf(FormValidationException.class)
                .hasMessageContaining("validation.question.correctOne");
    }

    private static QuestionForm question(QuestionType type, int options, Integer correctIndex, int... multiCorrect) {
        QuestionForm q = new QuestionForm();
        q.setType(type);
        q.setText("Question");
        q.setTimeLimitSeconds(30);
        q.setCorrectIndex(correctIndex);
        for (int j = 0; j < options; j++) {
            q.getOptions().add(new AnswerOptionForm(null, "Answer " + j));
        }
        for (int j : multiCorrect) {
            q.getOptions().get(j).setCorrect(true);
        }
        return q;
    }

    private List<String> errors(QuestionForm q) {
        return service.validateQuestion(q, 0).stream().map(FormValidationException.FieldMessage::code).toList();
    }

    @Test
    void singleChoiceNeeds2To6AnswersAndExactlyOneCorrect() {
        assertThat(errors(question(QuestionType.SINGLE_CHOICE, 4, 1))).isEmpty();
        assertThat(errors(question(QuestionType.SINGLE_CHOICE, 2, 0))).isEmpty();
        assertThat(errors(question(QuestionType.SINGLE_CHOICE, 6, 5))).isEmpty();
        assertThat(errors(question(QuestionType.SINGLE_CHOICE, 1, 0))).contains("validation.question.optionCount");
        assertThat(errors(question(QuestionType.SINGLE_CHOICE, 7, 0))).contains("validation.question.optionCount");
        assertThat(errors(question(QuestionType.SINGLE_CHOICE, 4, null))).contains("validation.question.correctOne");
    }

    @Test
    void multipleChoiceNeedsAtLeastOneCorrect() {
        assertThat(errors(question(QuestionType.MULTIPLE_CHOICE, 5, null, 0, 2, 4))).isEmpty();
        assertThat(errors(question(QuestionType.MULTIPLE_CHOICE, 3, null, 1))).isEmpty();
        assertThat(errors(question(QuestionType.MULTIPLE_CHOICE, 4, null))).contains("validation.question.correctAtLeastOne");
    }

    @Test
    void trueFalseHasExactlyTwoFixedAnswers() {
        assertThat(errors(question(QuestionType.TRUE_FALSE, 2, 0))).isEmpty();
        assertThat(errors(question(QuestionType.TRUE_FALSE, 3, 0))).contains("validation.question.trueFalseOptions");
        assertThat(errors(question(QuestionType.TRUE_FALSE, 2, null))).contains("validation.question.correctOne");
    }

    @Test
    void trueFalseTextsAreForcedOnSave() {
        when(userRepository.getReferenceById(1L)).thenReturn(teacher);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(math));
        when(joinCodeGenerator.generate()).thenReturn("222222");
        stubSave();
        QuizForm form = form(0);
        QuestionForm tf = question(QuestionType.TRUE_FALSE, 2, 1);
        tf.getOptions().get(0).setText("Yes");
        tf.getOptions().get(1).setText("Nope");
        form.getQuestions().add(tf);

        service.saveQuiz(null, form, 1L, true);

        ArgumentCaptor<Quiz> captor = ArgumentCaptor.forClass(Quiz.class);
        verify(quizRepository).save(captor.capture());
        Question saved = captor.getValue().getQuestions().get(0);
        assertThat(saved.getType()).isEqualTo(QuestionType.TRUE_FALSE);
        assertThat(saved.getOptions()).extracting(AnswerOption::getText).containsExactly("True", "False");
        assertThat(saved.getOptions()).extracting(AnswerOption::isCorrect).containsExactly(false, true);
    }

    @Test
    void multipleChoiceKeepsAllCorrectFlags() {
        when(userRepository.getReferenceById(1L)).thenReturn(teacher);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(math));
        when(joinCodeGenerator.generate()).thenReturn("333333");
        stubSave();
        QuizForm form = form(0);
        form.getQuestions().add(question(QuestionType.MULTIPLE_CHOICE, 5, null, 1, 3));

        service.saveQuiz(null, form, 1L, true);

        ArgumentCaptor<Quiz> captor = ArgumentCaptor.forClass(Quiz.class);
        verify(quizRepository).save(captor.capture());
        assertThat(captor.getValue().getQuestions().get(0).getOptions()).extracting(AnswerOption::isCorrect)
                .containsExactly(false, true, false, true, false);
    }

    @Test
    void invalidImageIsReportedUnderTheField() {
        when(userRepository.getReferenceById(1L)).thenReturn(teacher);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(math));
        when(joinCodeGenerator.generate()).thenReturn("444444");
        QuizForm form = form(1);
        form.getQuestions().get(0).setImage(new org.springframework.mock.web.MockMultipartFile(
                "image", "notes.txt", "text/plain", "hello".getBytes()));
        when(fileStorageService.validateImage(any())).thenThrow(
                new kz.iitu.quiz.exception.InvalidFileException("Only PNG, JPEG, WEBP or GIF images are allowed"));

        assertThatThrownBy(() -> service.saveQuiz(null, form, 1L, true))
                .isInstanceOfSatisfying(FormValidationException.class, e ->
                        assertThat(e.getErrors()).extracting(FormValidationException.FieldMessage::field)
                                .containsExactly("questions[0].image"));
        verify(fileStorageService, never()).storeImage(any());
        verify(quizRepository, never()).save(any());
    }

    @Test
    void onlyAuthorCanEditQuiz() {
        Quiz quiz = new Quiz();
        quiz.setId(5L);
        quiz.setAuthor(teacher);
        when(quizRepository.findWithDetailsById(5L)).thenReturn(Optional.of(quiz));

        assertThatThrownBy(() -> service.saveQuiz(5L, form(1), 2L, true))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.editForm(5L, 2L))
                .isInstanceOf(AccessDeniedException.class);
        verify(quizRepository, never()).save(any());
    }

    @Test
    void joinCodeMustBelongToPublishedQuiz() {
        Quiz draft = new Quiz();
        draft.setId(9L);
        draft.setStatus(QuizStatus.DRAFT);
        when(quizRepository.findByJoinCode("111111")).thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.findPublishedIdByJoinCode("111111"))
                .isInstanceOf(kz.iitu.quiz.exception.NotFoundException.class);
        assertThatThrownBy(() -> service.findPublishedIdByJoinCode("12ab"))
                .isInstanceOf(kz.iitu.quiz.exception.NotFoundException.class);

        draft.setStatus(QuizStatus.PUBLISHED);
        assertThat(service.findPublishedIdByJoinCode(" 111111 ")).isEqualTo(9L);
    }
}
