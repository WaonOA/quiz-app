package kz.iitu.quiz.security;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Long-lived refresh tokens with rotation. The successor of a token is derived from it (HMAC with the server
 * secret), so a token that was already exchanged returns the <em>same</em> successor for
 * {@code app.jwt.refresh-grace} (two browser tabs refreshing at once) without storing raw tokens. A replayed
 * stolen token therefore shares the user's chain, and any reuse after the window revokes every token of the user.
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
        return store(userId, Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    private String store(Long userId, String raw) {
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
        String successor = successor(rawToken);
        if (token.getRotatedAt() != null) {
            if (now.isAfter(token.getRotatedAt().plus(properties.refreshGrace()))) {
                repository.revokeAllForUser(token.getUserId(), now);
                throw new InvalidTokenException();
            }
            return new Rotation(token.getUserId(), successor); // already stored at the first rotation
        }
        token.setRotatedAt(now);
        return new Rotation(token.getUserId(), store(token.getUserId(), successor));
    }

    /** Signs the user out everywhere (e.g. after a password change). */
    @Transactional
    public void revokeAll(Long userId) {
        repository.revokeAllForUser(userId, clock.instant());
    }

    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(clock.instant());
            }
        });
    }

    private String successor(String rawToken) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] next = mac.doFinal(("refresh-successor:" + rawToken).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(next);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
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
