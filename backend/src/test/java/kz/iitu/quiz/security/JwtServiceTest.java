package kz.iitu.quiz.security;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.entity.Role;
import kz.iitu.quiz.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    static final String SECRET = "test-secret-test-secret-test-secret-123";

    static JwtProperties props(Duration accessTtl) {
        return new JwtProperties(SECRET, accessTtl, Duration.ofDays(30), Duration.ofSeconds(30));
    }

    static AppUserDetails teacher() {
        User user = new User("Teacher", "t@quiz.kz", "x", Role.TEACHER);
        user.setId(7L);
        return new AppUserDetails(user);
    }

    @Test
    void issuedTokenDecodesWithSubjectAndRole() {
        JwtService service = new JwtService(props(Duration.ofMinutes(15)), Clock.systemUTC());

        Jwt jwt = service.decoder().decode(service.issueAccessToken(teacher()));

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("TEACHER");
    }

    @Test
    void expiredTokenIsRejected() {
        // Issued an hour ago with a 15-minute lifetime.
        JwtService past = new JwtService(props(Duration.ofMinutes(15)), Clock.offset(Clock.systemUTC(), Duration.ofHours(-1)));
        JwtService service = new JwtService(props(Duration.ofMinutes(15)), Clock.systemUTC());
        String token = past.issueAccessToken(teacher());

        assertThatThrownBy(() -> service.decoder().decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtService other = new JwtService(new JwtProperties("another-secret-another-secret-another-1",
                Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofSeconds(30)), Clock.systemUTC());
        JwtService service = new JwtService(props(Duration.ofMinutes(15)), Clock.systemUTC());

        assertThatThrownBy(() -> service.decoder().decode(other.issueAccessToken(teacher())))
                .isInstanceOf(JwtException.class);
    }
}
