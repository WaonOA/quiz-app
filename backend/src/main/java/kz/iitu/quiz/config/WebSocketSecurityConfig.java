package kz.iitu.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.socket.EnableWebSocketSecurity;
import org.springframework.security.messaging.access.intercept.MessageMatcherDelegatingAuthorizationManager;

/**
 * Authorizes STOMP frames by role (the user comes from the token checked on CONNECT, see ApiWebSocketConfig;
 * its no-op csrfChannelInterceptor turns off the cookie-era CSRF check). Whether a user is the host or a
 * participant of a specific session is checked in LiveSessionService.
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
                .simpSubscribeDestMatchers("/topic/live/*/progress", "/topic/live/*/pace", "/topic/live/*/away")
                        .hasRole("TEACHER")
                .simpSubscribeDestMatchers("/topic/live/**").authenticated()
                .simpDestMatchers("/app/live/*/start", "/app/live/*/next", "/app/live/*/reveal",
                        "/app/live/*/finish", "/app/live/*/end").hasRole("TEACHER")
                .simpDestMatchers("/app/live/*/join", "/app/live/*/answer", "/app/live/*/advance",
                        "/app/live/*/boost", "/app/live/*/left").hasRole("STUDENT")
                .simpDestMatchers("/app/live/*/sync").authenticated()
                .anyMessage().denyAll();
        return messages.build();
    }
}
