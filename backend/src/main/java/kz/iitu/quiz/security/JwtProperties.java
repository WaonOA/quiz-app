package kz.iitu.quiz.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Token settings ({@code app.jwt.*}). The secret comes from the JWT_SECRET environment variable in production. */
@ConfigurationProperties("app.jwt")
public record JwtProperties(String secret, Duration accessTtl, Duration refreshTtl, Duration refreshGrace) {
}
