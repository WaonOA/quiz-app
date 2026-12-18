package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.BankQuestionDto;
import kz.iitu.quiz.dto.AnswerOptionForm;
import kz.iitu.quiz.dto.CatalogPage;
import kz.iitu.quiz.dto.PopularQuizDto;
import kz.iitu.quiz.dto.QuestionForm;
import kz.iitu.quiz.dto.QuizCardDto;
import kz.iitu.quiz.dto.QuizForm;
import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.ConflictException;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.FormValidationException.FieldMessage;
import kz.iitu.quiz.exception.InvalidFileException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class QuizService {

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final LiveAnswerRepository liveAnswerRepository;
    private final AttemptRepository attemptRepository;
    private final AssignmentRepository assignmentRepository;
    private final LiveSessionRepository liveSessionRepository;
    private final JoinCodeGenerator joinCodeGenerator;
    private final FileStorageService fileStorageService;

    // ---------------------------------------------------------------- reading

    public List<Category> listCategories() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    public static final int CATALOG_MAX_PAGE_SIZE = 50;
    /** Questions shown by one search in the question bank. */
    static final int BANK_SIZE = 30;

    /** One page of published public quizzes, optionally filtered by category and a search text. */
    public CatalogPage catalog(Long categoryId, String query, int page, int size) {
        int pageSize = Math.min(Math.max(size, 1), CATALOG_MAX_PAGE_SIZE);
        Page<Quiz> result = quizRepository.findCatalog(QuizStatus.PUBLISHED, categoryId, likePattern(query),
                PageRequest.of(Math.max(page, 0), pageSize));
        return new CatalogPage(toCards(result.getContent()), result.getNumber(), pageSize,
                result.getTotalElements(), result.getTotalPages());
    }

    /** Published public quizzes that were finished most often; quizzes nobody has finished are left out. */
    public List<PopularQuizDto> popular(int limit) {
        List<Object[]> rows = attemptRepository.countFinishedByPublicQuiz(QuizStatus.PUBLISHED,
                PageRequest.of(0, Math.min(Math.max(limit, 1), CATALOG_MAX_PAGE_SIZE)));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, QuizCardDto> cards = toCards(quizRepository.findAllById(rows.stream().map(r -> (Long) r[0]).toList()))
                .stream().collect(Collectors.toMap(QuizCardDto::id, Function.identity()));
        return rows.stream().map(r -> new PopularQuizDto(cards.get((Long) r[0]), ((Number) r[1]).longValue())).toList();
    }

    /** A lower-case LIKE pattern for a catalog search, or "" when nothing is searched. */
    static String likePattern(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return needle.isEmpty() ? "" : "%" + needle.replace("%", "").replace("_", "") + "%";
    }

    public List<QuizCardDto> quizzesByAuthor(Long authorId) {
        return toCards(quizRepository.findByAuthorIdOrderByUpdatedAtDesc(authorId));
    }

    public QuizCardDto getAuthorSummary(Long quizId, Long userId) {
        Quiz quiz = loadQuiz(quizId);
        requireAuthor(quiz, userId);
        return toCards(List.of(quiz)).get(0);
    }

    public QuizForm newForm() {
        QuizForm form = new QuizForm();
        form.getQuestions().add(QuestionForm.empty());
        return form;
    }

    public QuizForm editForm(Long quizId, Long userId) {
        Quiz quiz = loadQuiz(quizId);
        requireAuthor(quiz, userId);

        QuizForm form = new QuizForm();
        form.setTitle(quiz.getTitle());
        form.setDescription(quiz.getDescription());
        form.setCategoryId(quiz.getCategory() == null ? null : quiz.getCategory().getId());
        form.setPublicQuiz(quiz.isPublicQuiz());
        form.setShuffleQuestions(quiz.isShuffleQuestions());
        form.setFlashcards(quiz.isFlashcards());
        form.setMaxAttempts(quiz.getMaxAttempts());
        for (Question question : questionRepository.findWithOptionsByQuizId(quizId)) {
            form.getQuestions().add(questionForm(question));
        }
        return form;
    }

    private static QuestionForm questionForm(Question question) {
        QuestionForm qf = new QuestionForm();
        qf.setId(question.getId());
        qf.setType(question.getType());
        qf.setText(question.getText());
        qf.setExplanation(question.getExplanation());
        qf.setTimeLimitSeconds(question.getTimeLimitSeconds());
        qf.setImageUrl(question.getImageUrl());
        List<AnswerOption> options = question.getOptions();
        for (int i = 0; i < options.size(); i++) {
            AnswerOption option = options.get(i);
            qf.getOptions().add(new AnswerOptionForm(option.getId(), option.getText(), option.getMatchText(),
                    option.isCorrect()));
            if (option.isCorrect() && qf.getCorrectIndex() == null) {
                qf.setCorrectIndex(i);
            }
        }
        while (qf.getOptions().size() < QuestionForm.minOptions(qf.getType())) {
            qf.getOptions().add(new AnswerOptionForm());
        }
        return qf;
    }

    /** Questions the teacher can reuse: own ones and those of published public quizzes, newest first. */
    public List<BankQuestionDto> questionBank(Long teacherId, String query, boolean own) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT).replaceAll("[%_]", "");
        return questionRepository.findBank(teacherId, own, "%" + needle + "%", PageRequest.of(0, BANK_SIZE)).stream()
                .map(question -> {
                    QuestionForm form = questionForm(question);
                    form.setId(null);
                    form.getOptions().forEach(o -> o.setId(null));
                    form.setSourceId(question.getId());
                    User author = question.getQuiz().getAuthor();
                    return new BankQuestionDto(question.getId(), question.getQuiz().getTitle(), author.getFullName(),
                            author.getId().equals(teacherId), form);
                })
                .toList();
    }

    /** Finds a published quiz by its 6-digit join code. */
    public Long findPublishedIdByJoinCode(String code) {
        String trimmed = code == null ? "" : code.trim();
        if (!JoinCodeGenerator.isValidFormat(trimmed)) {
            throw new NotFoundException("dashboard.join.error.format");
        }
        return quizRepository.findByJoinCode(trimmed)
                .filter(Quiz::isPublished)
                .map(Quiz::getId)
                .orElseThrow(() -> new NotFoundException("dashboard.join.error.notFound", trimmed));
    }

    // ---------------------------------------------------------------- writing

    /**
     * Creates ({@code quizId == null}) or updates a quiz. {@code publish == false} saves it as a draft.
     *
     * @return id of the saved quiz
     */
    @Transactional
    public Long saveQuiz(Long quizId, QuizForm form, Long userId, boolean publish) {
        normalize(form);
        validateStructure(form);
        if (publish) {
            validatePublishable(form);
        }

        Quiz quiz;
        if (quizId == null) {
            quiz = new Quiz();
            quiz.setAuthor(userRepository.getReferenceById(userId));
            quiz.setJoinCode(joinCodeGenerator.generate());
        } else {
            quiz = loadQuiz(quizId);
            requireAuthor(quiz, userId);
        }

        Category category = form.getCategoryId() == null ? null : categoryRepository.findById(form.getCategoryId())
                .orElseThrow(() -> new FormValidationException("categoryId", "validation.category.unknown"));

        quiz.setTitle(form.getTitle().trim());
        quiz.setDescription(form.getDescription() == null ? null : form.getDescription().trim());
        quiz.setCategory(category);
        quiz.setPublicQuiz(form.isPublicQuiz());
        quiz.setShuffleQuestions(form.isShuffleQuestions());
        quiz.setFlashcards(form.isFlashcards());
        quiz.setMaxAttempts(form.getMaxAttempts());
        quiz.setStatus(publish ? QuizStatus.PUBLISHED : QuizStatus.DRAFT);

        List<String> storedNow = new ArrayList<>();
        try {
            applyQuestions(quiz, form.getQuestions(), storedNow);
            return quizRepository.save(quiz).getId();
        } catch (RuntimeException e) {
            storedNow.forEach(fileStorageService::delete); // don't leave orphan uploads behind
            throw e;
        }
    }

    /**
     * Copies the author's quiz as a new draft with its own join code; uploaded images are copied too.
     *
     * @return id of the copy
     */
    @Transactional
    public Long copyQuiz(Long quizId, Long userId) {
        Quiz source = loadQuiz(quizId);
        requireAuthor(source, userId);

        Quiz copy = new Quiz();
        copy.setAuthor(source.getAuthor());
        copy.setJoinCode(joinCodeGenerator.generate());
        copy.setTitle(source.getTitle());
        copy.setDescription(source.getDescription());
        copy.setCategory(source.getCategory());
        copy.setPublicQuiz(source.isPublicQuiz());
        copy.setShuffleQuestions(source.isShuffleQuestions());
        copy.setFlashcards(source.isFlashcards());
        copy.setMaxAttempts(source.getMaxAttempts());
        copy.setStatus(QuizStatus.DRAFT);

        List<String> storedNow = new ArrayList<>();
        try {
            for (Question question : questionRepository.findWithOptionsByQuizId(quizId)) {
                Question q = new Question(question.getType(), question.getText(), question.getTimeLimitSeconds(),
                        question.getOrderIndex());
                String image = fileStorageService.copy(question.getImageUrl());
                if (image != null && !image.equals(question.getImageUrl())) {
                    storedNow.add(image);
                }
                q.setImageUrl(image);
                q.setExplanation(question.getExplanation());
                for (AnswerOption option : question.getOptions()) {
                    AnswerOption o = new AnswerOption(option.getText(), option.isCorrect(), option.getOrderIndex());
                    o.setMatchText(option.getMatchText());
                    q.addOption(o);
                }
                copy.addQuestion(q);
            }
            return quizRepository.save(copy).getId();
        } catch (RuntimeException e) {
            storedNow.forEach(fileStorageService::delete);
            throw e;
        }
    }

    /**
     * Deletes the author's quiz with its questions and uploaded images. A quiz that students already took
     * (attempts or Live games) is kept, so nobody loses results: 409 {@code error.quiz.hasAttempts}.
     */
    @Transactional
    public void deleteQuiz(Long quizId, Long userId) {
        Quiz quiz = loadQuiz(quizId);
        requireAuthor(quiz, userId);
        if (attemptRepository.existsByQuizId(quizId) || liveSessionRepository.existsByQuizId(quizId)) {
            throw new ConflictException("error.quiz.hasAttempts");
        }
        List<String> images = quiz.getQuestions().stream().map(Question::getImageUrl).filter(Objects::nonNull).toList();
        assignmentRepository.deleteByQuizId(quizId);
        quizRepository.delete(quiz);
        deleteFilesAfterCommit(images);
    }

    /** True/False questions always get the fixed answers "True" / "False". */
    private void normalize(QuizForm form) {
        for (QuestionForm q : form.getQuestions()) {
            if (q.getType() == null) {
                q.setType(QuestionType.SINGLE_CHOICE);
            }
            if (q.getOptions() == null) {
                q.setOptions(new ArrayList<>());
            }
            if (q.getType() == QuestionType.OPEN || q.getType() == QuestionType.SLIDE) {
                q.setOptions(new ArrayList<>());
            }
            if (q.isTrueFalse()) {
                List<AnswerOptionForm> options = new ArrayList<>();
                for (int i = 0; i < QuestionForm.TRUE_FALSE_TEXTS.size(); i++) {
                    Long id = i < q.getOptions().size() && q.getOptions().get(i) != null
                            ? q.getOptions().get(i).getId() : null;
                    options.add(new AnswerOptionForm(id, QuestionForm.TRUE_FALSE_TEXTS.get(i)));
                }
                q.setOptions(options);
            }
        }
    }

    private void applyQuestions(Quiz quiz, List<QuestionForm> forms, List<String> storedNow) {
        Map<Long, Question> existing = quiz.getQuestions().stream()
                .filter(q -> q.getId() != null)
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        Set<Long> answered = answeredQuestionIds(existing.keySet());

        Set<Long> keptIds = forms.stream().map(QuestionForm::getId).filter(Objects::nonNull)
                .filter(existing::containsKey).collect(Collectors.toSet());
        List<Question> removed = existing.values().stream().filter(q -> !keptIds.contains(q.getId())).toList();
        if (removed.stream().anyMatch(q -> answered.contains(q.getId()))) {
            throw new FormValidationException(null, "validation.question.removeAnswered");
        }

        // Validate all uploads and option changes before touching anything.
        List<FieldMessage> errors = new ArrayList<>();
        for (int i = 0; i < forms.size(); i++) {
            QuestionForm qf = forms.get(i);
            if (hasUpload(qf)) {
                try {
                    fileStorageService.validateImage(qf.getImage());
                } catch (InvalidFileException e) {
                    errors.add(new FieldMessage(field(i, "image"), e.getCode(), e.getArgs()));
                }
            }
            Question question = qf.getId() != null ? existing.get(qf.getId()) : null;
            if (question != null && answered.contains(question.getId())
                    && qf.getOptions().size() < question.getOptions().size()) {
                errors.add(new FieldMessage(field(i, "options"), "validation.question.shrinkAnswered", i + 1));
            }
        }
        if (!errors.isEmpty()) {
            throw new FormValidationException(errors);
        }

        List<String> deleteAfterCommit = new ArrayList<>();
        removed.forEach(q -> {
            if (q.getImageUrl() != null) {
                deleteAfterCommit.add(q.getImageUrl());
            }
        });
        quiz.getQuestions().removeAll(removed);

        for (int i = 0; i < forms.size(); i++) {
            QuestionForm qf = forms.get(i);
            Question question = qf.getId() != null ? existing.get(qf.getId()) : null;
            if (question == null) {
                question = new Question();
                quiz.addQuestion(question);
            }
            question.setType(qf.getType());
            question.setText(qf.getText().trim());
            question.setExplanation(blankToNull(qf.getExplanation()));
            question.setTimeLimitSeconds(qf.getTimeLimitSeconds());
            question.setOrderIndex(i);
            applyOptions(question, qf);

            String oldImage = question.getImageUrl();
            if (hasUpload(qf)) {
                String url = fileStorageService.storeImage(qf.getImage());
                storedNow.add(url);
                question.setImageUrl(url);
            } else if (qf.isRemoveImage()) {
                question.setImageUrl(null);
            } else if (question.getId() == null && qf.getSourceId() != null) {
                String copy = copyBankImage(qf.getSourceId(), quiz.getAuthor().getId());
                if (copy != null) {
                    storedNow.add(copy);
                    question.setImageUrl(copy);
                }
            }
            if (oldImage != null && !oldImage.equals(question.getImageUrl())) {
                deleteAfterCommit.add(oldImage);
            }
        }
        deleteFilesAfterCommit(deleteAfterCommit);
    }

    /** A copy of the bank question's picture, or null if it has none or the teacher may not use the question. */
    private String copyBankImage(Long sourceId, Long teacherId) {
        return questionRepository.findById(sourceId)
                .filter(q -> q.getImageUrl() != null)
                .filter(q -> q.getQuiz().getAuthor().getId().equals(teacherId)
                        || (q.getQuiz().isPublished() && q.getQuiz().isPublicQuiz()))
                .map(q -> fileStorageService.copy(q.getImageUrl()))
                .orElse(null);
    }

    private void applyOptions(Question question, QuestionForm qf) {
        Set<Integer> correct = correctIndexes(qf);
        List<AnswerOption> options = question.getOptions();
        int count = qf.getOptions().size();
        while (options.size() > count) {
            options.remove(options.size() - 1);
        }
        for (int i = 0; i < count; i++) {
            AnswerOption option;
            if (i < options.size()) {
                option = options.get(i);
            } else {
                option = new AnswerOption();
                question.addOption(option);
            }
            option.setText(qf.getOptions().get(i).getText().trim());
            option.setMatchText(qf.getType() == QuestionType.MATCHING
                    ? qf.getOptions().get(i).getMatchText().trim() : null);
            option.setOrderIndex(i);
            option.setCorrect(correct.contains(i));
        }
    }

    /**
     * Indexes of the options marked correct: checkboxes for MULTIPLE_CHOICE, the radio for SINGLE_CHOICE and
     * TRUE_FALSE, none for a poll, and every option for the types where the options are the solution.
     */
    static Set<Integer> correctIndexes(QuestionForm q) {
        if (q.getType() == QuestionType.POLL) {
            return Set.of();
        }
        if (q.getType() != null && !q.getType().isChoice()) {
            return IntStream.range(0, q.getOptions().size()).boxed().collect(Collectors.toSet());
        }
        if (q.isMultiple()) {
            return IntStream.range(0, q.getOptions().size())
                    .filter(i -> q.getOptions().get(i) != null && q.getOptions().get(i).isCorrect())
                    .boxed().collect(Collectors.toSet());
        }
        Integer index = q.getCorrectIndex();
        return index == null || index < 0 || index >= q.getOptions().size() ? Set.of() : Set.of(index);
    }

    /** Rules that apply to both drafts and published quizzes (see the table in the README). */
    void validateStructure(QuizForm form) {
        List<FieldMessage> errors = new ArrayList<>();
        if (isBlank(form.getTitle())) {
            errors.add(new FieldMessage("title", "validation.title.required"));
        }
        for (int i = 0; i < form.getQuestions().size(); i++) {
            errors.addAll(validateQuestion(form.getQuestions().get(i), i));
        }
        if (!errors.isEmpty()) {
            throw new FormValidationException(errors);
        }
    }

    List<FieldMessage> validateQuestion(QuestionForm q, int i) {
        List<FieldMessage> errors = new ArrayList<>();
        int n = i + 1; // messages say "Question {0}: ..."
        QuestionType type = q.getType() == null ? QuestionType.SINGLE_CHOICE : q.getType();
        if (isBlank(q.getText())) {
            errors.add(new FieldMessage(field(i, "text"), "validation.question.textRequired", n));
        }
        int size = q.getOptions() == null ? 0 : q.getOptions().size();
        if (type == QuestionType.TRUE_FALSE) {
            if (size != 2) {
                errors.add(new FieldMessage(field(i, "options"), "validation.question.trueFalseOptions", n));
            }
        } else if (size < QuestionForm.minOptions(type) || size > QuestionForm.MAX_OPTIONS) {
            errors.add(new FieldMessage(field(i, "options"), "validation.question.optionCount", n,
                    QuestionForm.minOptions(type), QuestionForm.MAX_OPTIONS));
        } else if (q.getOptions().stream().anyMatch(o -> o == null || isBlank(o.getText()))) {
            errors.add(new FieldMessage(field(i, "options"), "validation.question.optionsBlank", n));
        } else if (type == QuestionType.MATCHING
                && q.getOptions().stream().anyMatch(o -> isBlank(o.getMatchText()))) {
            errors.add(new FieldMessage(field(i, "options"), "validation.question.matchBlank", n));
        }
        int correct = size == 0 ? 0 : correctIndexes(q).size();
        if (type == QuestionType.MULTIPLE_CHOICE) {
            if (correct < 1) {
                errors.add(new FieldMessage(field(i, "options"), "validation.question.correctAtLeastOne", n));
            }
        } else if ((type == QuestionType.SINGLE_CHOICE || type == QuestionType.TRUE_FALSE) && correct != 1) {
            errors.add(new FieldMessage(field(i, "correctIndex"), "validation.question.correctOne", n));
        }
        if (q.getTimeLimitSeconds() == null || q.getTimeLimitSeconds() < QuestionForm.MIN_TIME
                || q.getTimeLimitSeconds() > QuestionForm.MAX_TIME) {
            errors.add(new FieldMessage(field(i, "timeLimitSeconds"), "validation.question.timeRange", n,
                    QuestionForm.MIN_TIME, QuestionForm.MAX_TIME));
        }
        return errors;
    }

    /** Extra rules for publishing: all fields filled and at least one question. */
    void validatePublishable(QuizForm form) {
        List<FieldMessage> errors = new ArrayList<>();
        if (isBlank(form.getDescription())) {
            errors.add(new FieldMessage("description", "validation.publish.description"));
        }
        if (form.getCategoryId() == null) {
            errors.add(new FieldMessage("categoryId", "validation.publish.category"));
        }
        if (form.getQuestions().isEmpty()) {
            errors.add(new FieldMessage(null, "validation.publish.questions"));
        }
        if (!errors.isEmpty()) {
            throw new FormValidationException(errors);
        }
    }

    // ---------------------------------------------------------------- helpers

    Quiz loadQuiz(Long quizId) {
        return quizRepository.findWithDetailsById(quizId)
                .orElseThrow(() -> new NotFoundException("error.quiz.notFound"));
    }

    static void requireAuthor(Quiz quiz, Long userId) {
        if (quiz.getAuthor() == null || !Objects.equals(quiz.getAuthor().getId(), userId)) {
            throw new AccessDeniedException("error.quiz.notAuthor");
        }
    }

    private Set<Long> answeredQuestionIds(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> answered = new HashSet<>(attemptAnswerRepository.findAnsweredQuestionIds(questionIds));
        answered.addAll(liveAnswerRepository.findAnsweredQuestionIds(questionIds));
        return answered;
    }

    private void deleteFilesAfterCommit(List<String> urls) {
        if (urls.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    urls.forEach(fileStorageService::delete);
                }
            });
        } else {
            urls.forEach(fileStorageService::delete);
        }
    }

    private static boolean hasUpload(QuestionForm qf) {
        MultipartFile image = qf.getImage();
        return image != null && !image.isEmpty();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static String field(int questionIndex, String property) {
        return "questions[" + questionIndex + "]." + property;
    }

    private List<QuizCardDto> toCards(List<Quiz> quizzes) {
        if (quizzes.isEmpty()) {
            return List.of();
        }
        Map<Long, long[]> summary = new HashMap<>();
        for (Object[] row : questionRepository.summarizeByQuizIds(quizzes.stream().map(Quiz::getId).toList())) {
            summary.put((Long) row[0], new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue()});
        }
        return quizzes.stream().map(q -> {
            long[] s = summary.getOrDefault(q.getId(), new long[]{0, 0});
            return new QuizCardDto(q.getId(), q.getTitle(), q.getDescription(),
                    q.getCategory() == null ? null : q.getCategory().getCode(),
                    q.getCategory() == null ? null : q.getCategory().getName(),
                    q.getAuthor().getId(), q.getAuthor().getFullName(), s[0], s[1], q.getStatus(), q.isPublicQuiz(), q.getJoinCode(),
                    q.isFlashcards());
        }).toList();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
