package kz.iitu.quiz.config;

import kz.iitu.quiz.entity.*;
import kz.iitu.quiz.repository.*;
import kz.iitu.quiz.service.AttemptService;
import kz.iitu.quiz.service.JoinCodeGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Migrates data from older schema versions and fills an empty database with demo content. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final String DEMO_PASSWORD = "password123";
    private static final String TEACHER_EMAIL = "teacher@quiz.kz";
    static final String LIVE_DEMO_TITLE = "Live demo";
    /** Built-in categories: code → original (English) name. Names are shown translated via {@code category.<code>}. */
    private static final Map<String, String> CATEGORIES = new LinkedHashMap<>();

    static {
        CATEGORIES.put("math", "Math");
        CATEGORIES.put("physics", "Physics");
        CATEGORIES.put("history", "History");
        CATEGORIES.put("programming", "Programming");
        CATEGORIES.put("biology", "Biology");
        CATEGORIES.put("english", "English");
        CATEGORIES.put("management", "Management");
        CATEGORIES.put("finance", "Financial literacy");
    }

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;
    private final PasswordEncoder passwordEncoder;
    private final JoinCodeGenerator joinCodeGenerator;
    private final JdbcTemplate jdbcTemplate;

    /** Not transactional on purpose: a skipped migration statement must not abort the seeding. */
    @Override
    public void run(String... args) {
        migrate();
        Set<String> existing = categoryRepository.findAll().stream().map(Category::getCode).collect(Collectors.toSet());
        CATEGORIES.forEach((code, name) -> {
            if (!existing.contains(code) && categoryRepository.findByName(name).isEmpty()) {
                categoryRepository.save(new Category(code, name));
            }
        });
        Map<String, Category> categories = categoryRepository.findAll().stream()
                .filter(c -> c.getCode() != null)
                .collect(Collectors.toMap(Category::getCode, Function.identity()));
        if (userRepository.count() == 0) {
            // Only into an empty database: a demo quiz that was deleted must not come back.
            seedDemo(categories);
            seedLiveDemo(categories);
        }
    }

    /**
     * Brings data written by older versions up to date. Every statement is idempotent and portable SQL:
     * - questions created before question types existed become SINGLE_CHOICE;
     * - the old single {@code attempt_answers.selected_option_id} moves into {@code attempt_answer_options};
     * - the check generated for the first three question types is dropped: ddl-auto never updates it,
     *   so it would refuse every type added later (the enum itself guards the values).
     */
    void migrate() {
        execute("alter table questions drop constraint if exists questions_type_check");
        execute("update questions set type = 'SINGLE_CHOICE' where type is null");
        execute("update attempts set is_live = false where is_live is null");
        int moved = execute("""
                insert into attempt_answer_options (attempt_answer_id, answer_option_id)
                select aa.id, aa.selected_option_id from attempt_answers aa
                where aa.selected_option_id is not null
                  and not exists (select 1 from attempt_answer_options x
                                  where x.attempt_answer_id = aa.id and x.answer_option_id = aa.selected_option_id)
                """);
        execute("update attempt_answers set selected_option_id = null where selected_option_id is not null");
        // Categories created before categories had codes: give the built-in ones their code (for translation).
        CATEGORIES.forEach((code, name) -> execute("update categories set code = '" + code + "' where name = '"
                + name + "' and code is null and not exists (select 1 from categories c where c.code = '" + code + "')"));
        if (moved > 0) {
            log.info("Migrated {} answers to attempt_answer_options", moved);
        }
    }

    private int execute(String sql) {
        try {
            return jdbcTemplate.update(sql);
        } catch (RuntimeException e) {
            log.warn("Migration statement skipped: {}", e.getMessage());
            return 0;
        }
    }

    // ---------------------------------------------------------------- base demo data

    private void seedDemo(Map<String, Category> categories) {
        log.info("Empty database — creating demo data");
        String hash = passwordEncoder.encode(DEMO_PASSWORD);
        User teacher = userRepository.save(new User("Aigerim Teacher", TEACHER_EMAIL, hash, Role.TEACHER));
        User student1 = userRepository.save(new User("Dias Student", "student1@quiz.kz", hash, Role.STUDENT));
        User student2 = userRepository.save(new User("Aruzhan Student", "student2@quiz.kz", hash, Role.STUDENT));

        Quiz math = quizRepository.save(quiz(teacher, categories.get("math"), "Algebra basics",
                "Linear equations, powers and simple arithmetic.", "100001", List.of(
                        single("2 + 2 × 2 = ?", 20, 1, "8", "6", "4", "10"),
                        single("Solve: 3x = 12", 30, 2, "3", "36", "4", "9"),
                        single("What is 5²?", 20, 3, "10", "15", "20", "25"),
                        single("√81 = ?", 20, 0, "9", "8", "7", "18"),
                        single("Solve: x − 7 = 3", 30, 1, "4", "10", "−4", "21"),
                        multiple("Which of these numbers are prime?", 40, Set.of(0, 2, 4), "2", "9", "11", "15", "17"),
                        trueFalse("Zero is an even number.", 20, true))));

        Quiz java = quizRepository.save(quiz(teacher, categories.get("programming"), "Java fundamentals",
                "Core Java syntax and OOP concepts.", "100002", List.of(
                        single("Which keyword creates a subclass?", 30, 2, "implements", "super", "extends", "inherits"),
                        single("Size of int in Java?", 20, 1, "16 bits", "32 bits", "64 bits", "Depends on OS"),
                        single("Which collection forbids duplicates?", 30, 3, "List", "ArrayList", "Queue", "Set"),
                        single("Default value of a boolean field?", 20, 0, "false", "true", "null", "0"),
                        single("Which method starts a Java application?", 30, 1, "start()", "main()", "run()", "init()"),
                        multiple("Which of these are primitive types?", 40, Set.of(0, 2, 3), "int", "String", "double", "char"),
                        trueFalse("Strings in Java are immutable.", 20, true))));

        Quiz history = quizRepository.save(quiz(teacher, categories.get("history"), "World history",
                "Key events and dates of world history.", "100003", List.of(
                        single("In which year did World War II end?", 30, 2, "1918", "1939", "1945", "1950"),
                        single("Who was the first man in space?", 30, 0, "Yuri Gagarin", "Neil Armstrong",
                                "Buzz Aldrin", "John Glenn"),
                        single("Kazakhstan declared independence in…", 30, 3, "1985", "1990", "1993", "1991"),
                        single("The Great Wall is located in…", 20, 1, "Japan", "China", "India", "Mongolia"),
                        single("Which empire built Machu Picchu?", 30, 2, "Aztec", "Maya", "Inca", "Roman"),
                        trueFalse("The Roman Empire existed before the Mongol Empire.", 20, true),
                        multiple("Which of these cities were capitals of Kazakhstan?", 40, Set.of(0, 1),
                                "Almaty", "Astana", "Shymkent", "Karaganda"))));

        LocalDateTime now = LocalDateTime.now();
        attempt(math, student1, now.minusDays(1), new boolean[]{true, true, true, false, true, false, true}, 140);
        attempt(math, student2, now.minusDays(3), new boolean[]{true, true, true, true, true, true, true}, 150);
        attempt(math, student2, now.minusDays(12), new boolean[]{false, true, false, true, false, false, true}, 170);
        attempt(java, student1, now.minusDays(2), new boolean[]{true, false, true, true, false, true, true}, 160);
        attempt(java, student2, now.minusDays(20), new boolean[]{true, true, true, true, false, false, true}, 130);
        attempt(history, student1, now.minusDays(5), new boolean[]{true, true, false, true, true, true, false}, 165);
        attempt(history, student2, now.minusDays(40), new boolean[]{false, true, true, true, false, true, true}, 180);

        // One abandoned attempt, so the completion rate is below 100%.
        Attempt abandoned = new Attempt(math, student1, now.minusDays(6));
        abandoned.setFinishedAt(now.minusDays(6).plusSeconds(30));
        abandoned.setTimeSpentSeconds(30);
        attemptRepository.save(abandoned);
    }

    /** A mixed-type quiz with a picture, used for the Live mode demo. Added once, also to existing databases. */
    private void seedLiveDemo(Map<String, Category> categories) {
        if (quizRepository.existsByTitle(LIVE_DEMO_TITLE)) {
            return;
        }
        Optional<User> teacher = userRepository.findByEmailIgnoreCase(TEACHER_EMAIL);
        if (teacher.isEmpty()) {
            return;
        }
        Question shape = single("How many sides does the shape in the picture have?", 20, 1, "Two", "Three", "Four", "Five");
        shape.setImageUrl("/images/demo/triangle.png");
        quizRepository.save(quiz(teacher.get(), categories.get("math"), LIVE_DEMO_TITLE,
                "Five quick questions of every type — made for playing live with the class.",
                joinCodeGenerator.generate(), List.of(
                        shape,
                        trueFalse("The sum of the angles of a triangle is 180°.", 15, true),
                        multiple("Which of these numbers are even?", 25, Set.of(0, 2, 3), "4", "7", "10", "12", "15"),
                        single("What is 7 × 8?", 15, 2, "54", "48", "56", "64"),
                        trueFalse("A square is a special kind of rectangle.", 15, true))));
        log.info("Created the \"{}\" quiz", LIVE_DEMO_TITLE);
    }

    // ---------------------------------------------------------------- builders

    private Quiz quiz(User author, Category category, String title, String description, String code,
                      List<Question> questions) {
        Quiz quiz = new Quiz();
        quiz.setAuthor(author);
        quiz.setCategory(category);
        quiz.setTitle(title);
        quiz.setDescription(description);
        quiz.setJoinCode(code);
        quiz.setStatus(QuizStatus.PUBLISHED);
        quiz.setPublicQuiz(true);
        for (int i = 0; i < questions.size(); i++) {
            questions.get(i).setOrderIndex(i);
            quiz.addQuestion(questions.get(i));
        }
        return quiz;
    }

    private static Question single(String text, int seconds, int correctIndex, String... options) {
        return build(QuestionType.SINGLE_CHOICE, text, seconds, Set.of(correctIndex), options);
    }

    private static Question multiple(String text, int seconds, Set<Integer> correct, String... options) {
        return build(QuestionType.MULTIPLE_CHOICE, text, seconds, correct, options);
    }

    private static Question trueFalse(String text, int seconds, boolean answer) {
        return build(QuestionType.TRUE_FALSE, text, seconds, Set.of(answer ? 0 : 1), "True", "False");
    }

    private static Question build(QuestionType type, String text, int seconds, Set<Integer> correct, String... options) {
        Question question = new Question(type, text, seconds, 0);
        for (int i = 0; i < options.length; i++) {
            question.addOption(new AnswerOption(options[i], correct.contains(i), i));
        }
        return question;
    }

    /** Creates a completed attempt; {@code correct[i]} says whether question i was answered correctly. */
    private void attempt(Quiz quiz, User student, LocalDateTime startedAt, boolean[] correct, long seconds) {
        Attempt attempt = new Attempt(quiz, student, startedAt);
        int total = quiz.getQuestions().size();
        int correctCount = 0;
        for (int i = 0; i < total; i++) {
            Question question = quiz.getQuestions().get(i);
            boolean isCorrect = i < correct.length && correct[i];
            Set<AnswerOption> chosen = isCorrect
                    ? question.getOptions().stream().filter(AnswerOption::isCorrect).collect(Collectors.toSet())
                    : question.getOptions().stream().filter(o -> !o.isCorrect()).limit(1).collect(Collectors.toSet());
            attempt.addAnswer(new AttemptAnswer(question, chosen, null, isCorrect));
            if (isCorrect) {
                correctCount++;
            }
        }
        attempt.setCorrectCount(correctCount);
        attempt.setIncorrectCount(total - correctCount);
        attempt.setScorePercent(AttemptService.scorePercent(correctCount, total));
        attempt.setTimeSpentSeconds(seconds);
        attempt.setFinishedAt(startedAt.plusSeconds(seconds));
        attempt.setCompleted(true);
        attemptRepository.save(attempt);
    }
}
