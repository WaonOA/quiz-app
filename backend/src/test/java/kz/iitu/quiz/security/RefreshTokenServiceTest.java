package kz.iitu.quiz.security;

import kz.iitu.quiz.support.MutableClock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import({RefreshTokenService.class, RefreshTokenServiceTest.Config.class})
class RefreshTokenServiceTest {

    @TestConfiguration
    static class Config {
        @Bean
        MutableClock clock() {
            return new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        }

        @Bean
        JwtProperties jwtProperties() {
            return JwtServiceTest.props(Duration.ofMinutes(15));
        }
    }

    @Autowired RefreshTokenService service;
    @Autowired RefreshTokenRepository repository;
    @Autowired MutableClock clock;

    @Test
    void rotateReturnsNewTokenForSameUser() {
        String t1 = service.issue(5L);

        RefreshTokenService.Rotation rotation = service.rotate(t1);

        assertThat(rotation.userId()).isEqualTo(5L);
        assertThat(rotation.newRawToken()).isNotBlank().isNotEqualTo(t1);
    }

    @Test
    void reuseWithinGraceReturnsTheSameSuccessor() {
        String t1 = service.issue(5L);
        String t2 = service.rotate(t1).newRawToken();
        clock.advance(Duration.ofSeconds(20));

        RefreshTokenService.Rotation again = service.rotate(t1);

        assertThat(again.userId()).isEqualTo(5L);
        assertThat(again.newRawToken()).isEqualTo(t2);
    }

    @Test
    void stolenTokenReplayedInGraceSharesTheChainSoLaterReuseIsDetected() {
        String t1 = service.issue(5L);
        String userToken = service.rotate(t1).newRawToken();
        String thiefToken = service.rotate(t1).newRawToken(); // replay within the window: same successor
        assertThat(thiefToken).isEqualTo(userToken);

        service.rotate(thiefToken);                 // thief rotates first
        clock.advance(Duration.ofSeconds(31));
        assertThatThrownBy(() -> service.rotate(userToken)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void reuseAfterGraceRevokesWholeChain() {
        String t1 = service.issue(5L);
        String t2 = service.rotate(t1).newRawToken();
        clock.advance(Duration.ofSeconds(31));

        assertThatThrownBy(() -> service.rotate(t1)).isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> service.rotate(t2)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void revokedTokenIsRejected() {
        String t1 = service.issue(5L);
        service.revoke(t1);

        assertThatThrownBy(() -> service.rotate(t1)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        String t1 = service.issue(5L);
        clock.advance(Duration.ofDays(31));

        assertThatThrownBy(() -> service.rotate(t1)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void unknownTokenIsRejected() {
        assertThatThrownBy(() -> service.rotate("nope")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void rawTokenIsNotStored() {
        String t1 = service.issue(5L);

        assertThat(repository.findAll()).allSatisfy(token -> assertThat(token.getTokenHash()).isNotEqualTo(t1));
        assertThat(repository.findByTokenHash(RefreshTokenService.hash(t1))).isPresent();
    }
}
