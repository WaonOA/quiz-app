package kz.iitu.quiz.service;

import kz.iitu.quiz.repository.QuizRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

/** Generates unique 6-digit join codes, checking uniqueness against the database. */
@Service
public class JoinCodeGenerator {

    static final int MAX_TRIES = 50;

    private final QuizRepository quizRepository;
    private final RandomGenerator random;

    @Autowired
    public JoinCodeGenerator(QuizRepository quizRepository) {
        this(quizRepository, new SecureRandom());
    }

    JoinCodeGenerator(QuizRepository quizRepository, RandomGenerator random) {
        this.quizRepository = quizRepository;
        this.random = random;
    }

    public String generate() {
        for (int i = 0; i < MAX_TRIES; i++) {
            String code = String.format("%06d", random.nextInt(1_000_000));
            if (!quizRepository.existsByJoinCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique join code");
    }

    public static boolean isValidFormat(String code) {
        return code != null && code.matches("\\d{6}");
    }
}
