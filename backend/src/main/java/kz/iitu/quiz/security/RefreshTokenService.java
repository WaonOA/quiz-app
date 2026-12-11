package kz.iitu.quiz.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Long-lived refresh tokens with rotation. A token that was already exchanged still works for
 * {@code app.jwt.refresh-grace} (two browser tabs refreshing at once); reuse after that is treated as theft
 * and revokes every token of the user.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    public record Rotation(Long userId, String newRawToken) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final JwtProperties properties;
    private final Clock clock;

    @Transactional
    public String issue(Long userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.save(new RefreshToken(userId, hash(raw), clock.instant().plus(properties.refreshTtl())));
        return raw;
    }

    /** noRollbackFor: revoking the chain on reuse must be saved even though the call fails. */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public Rotation rotate(String rawToken) {
        Instant now = clock.instant();
        RefreshToken token = repository.findByTokenHash(hash(rawToken)).orElseThrow(InvalidTokenException::new);
        if (token.getRevokedAt() != null || !token.getExpiresAt().isAfter(now)) {
            throw new InvalidTokenException();
        }
        if (token.getRotatedAt() != null) {
            if (now.isAfter(token.getRotatedAt().plus(properties.refreshGrace()))) {
                repository.revokeAllForUser(token.getUserId(), now);
                throw new InvalidTokenException();
            }
        } else {
            token.setRotatedAt(now);
        }
        return new Rotation(token.getUserId(), issue(token.getUserId()));
    }

    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(clock.instant());
            }
        });
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
