package kz.iitu.quiz.service;

import kz.iitu.quiz.repository.QuizRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JoinCodeGeneratorTest {

    @Mock QuizRepository quizRepository;
    @Mock RandomGenerator random;

    @Test
    void generatesSixDigitCodeWithLeadingZeros() {
        when(random.nextInt(anyInt())).thenReturn(42);
        when(quizRepository.existsByJoinCode("000042")).thenReturn(false);

        String code = new JoinCodeGenerator(quizRepository, random).generate();

        assertThat(code).isEqualTo("000042").matches("\\d{6}");
    }

    @Test
    void retriesUntilCodeIsUnique() {
        when(random.nextInt(anyInt())).thenReturn(123456, 123456, 654321);
        when(quizRepository.existsByJoinCode("123456")).thenReturn(true);
        when(quizRepository.existsByJoinCode("654321")).thenReturn(false);

        String code = new JoinCodeGenerator(quizRepository, random).generate();

        assertThat(code).isEqualTo("654321");
        verify(quizRepository, times(2)).existsByJoinCode("123456");
    }

    @Test
    void failsAfterTooManyCollisions() {
        when(random.nextInt(anyInt())).thenReturn(1);
        when(quizRepository.existsByJoinCode(anyString())).thenReturn(true);

        assertThatThrownBy(() -> new JoinCodeGenerator(quizRepository, random).generate())
                .isInstanceOf(IllegalStateException.class);
        verify(quizRepository, times(JoinCodeGenerator.MAX_TRIES)).existsByJoinCode(anyString());
    }

    @Test
    void realGeneratorProducesValidCodes() {
        when(quizRepository.existsByJoinCode(anyString())).thenReturn(false);
        JoinCodeGenerator generator = new JoinCodeGenerator(quizRepository);
        for (int i = 0; i < 100; i++) {
            assertThat(JoinCodeGenerator.isValidFormat(generator.generate())).isTrue();
        }
    }
}
