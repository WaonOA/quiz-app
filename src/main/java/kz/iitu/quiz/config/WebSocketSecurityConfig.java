package kz.iitu.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.socket.EnableWebSocketSecurity;
import org.springframework.security.messaging.access.intercept.MessageMatcherDelegatingAuthorizationManager;

/**
 * Authorizes STOMP frames. {@code @EnableWebSocketSecurity} also requires the CSRF token in the CONNECT
 * headers. Whether a user is the host or a participant of a specific session is checked in LiveSessionService.
 */
@Configuration
@EnableWebSocketSecurity
public class WebSocketSecurityConfig {

    @Bean
    public AuthorizationManager<Message<?>> messageAuthorizationManager(
            MessageMatcherDelegatingAuthorizationManager.Builder messages) {
        messages
                .nullDestMatcher().authenticated()
                .simpSubscribeDestMatchers("/user/queue/live/**").authenticated()
                .simpSubscribeDestMatchers("/topic/live/*/progress").hasRole("TEACHER")
                .simpSubscribeDestMatchers("/topic/live/**").authenticated()
                .simpDestMatchers("/app/live/*/start", "/app/live/*/next", "/app/live/*/reveal",
                        "/app/live/*/finish", "/app/live/*/end").hasRole("TEACHER")
                .simpDestMatchers("/app/live/*/join", "/app/live/*/answer").hasRole("STUDENT")
                .simpDestMatchers("/app/live/*/sync").authenticated()
                .anyMessage().denyAll();
        return messages.build();
    }
}
