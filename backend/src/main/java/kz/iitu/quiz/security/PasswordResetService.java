package kz.iitu.quiz.security;

import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.exception.ConflictException;
import kz.iitu.quiz.repository.UserRepository;
import kz.iitu.quiz.service.PasswordResetMailer;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

/** "Forgot password": a link from a letter lets the user set a new password once. */
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    static final Duration LIFETIME = Duration.ofHours(1);
    /** A second letter is not sent sooner, so nobody can flood a mailbox. */
    static final Duration PAUSE = Duration.ofMinutes(1);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PasswordResetTokenRepository repository;
    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailer mailer;
    private final Clock clock;

    /** Silent for an unknown email: the answer must not tell who has an account. */
    @Transactional
    public void request(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalized).filter(u -> !u.isGuest()).orElse(null);
        if (user == null) {
            return;
        }
        Instant now = clock.instant();
        Optional<PasswordResetToken> previous = repository.findByUserId(user.getId());
        if (previous.isPresent()) {
            if (previous.get().getCreatedAt().plus(PAUSE).isAfter(now)) {
                return;
            }
            repository.delete(previous.get());
            repository.flush();
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.save(new PasswordResetToken(user.getId(), RefreshTokenService.hash(raw), now));
        mailer.send(user.getEmail(), user.getPreferredLanguage(), raw);
    }

    /** Sets the new password, uses up the link and signs the user out everywhere. */
    @Transactional
    public void reset(String rawToken, String newPassword) {
        PasswordResetToken token = repository.findByTokenHash(RefreshTokenService.hash(rawToken))
                .filter(t -> t.getCreatedAt().plus(LIFETIME).isAfter(clock.instant()))
                .orElseThrow(() -> new ConflictException("error.reset.invalid"));
        User user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new ConflictException("error.reset.invalid"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        repository.delete(token);
        refreshTokenService.revokeAll(user.getId());
    }
}
