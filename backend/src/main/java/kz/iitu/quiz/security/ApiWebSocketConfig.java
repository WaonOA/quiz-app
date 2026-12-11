package kz.iitu.quiz.security;

import kz.iitu.quiz.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.Arrays;

/**
 * The Live STOMP endpoint {@code /ws}: plain WebSocket (no SockJS), authenticated by the access token in the
 * CONNECT frame. Runs before Spring Security's channel interceptors (which use {@code HIGHEST_PRECEDENCE + 100}),
 * so the role rules of WebSocketSecurityConfig see the JWT user.
 */
@Configuration
@Order(Ordered.HIGHEST_PRECEDENCE + 99)
public class ApiWebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtDecoder jwtDecoder;
    private final JwtUserConverter userConverter;

    private final String[] allowedOrigins;

    public ApiWebSocketConfig(JwtDecoder jwtDecoder, UserRepository userRepository,
                              @Value("${app.cors.allowed-origins:}") String[] allowedOrigins) {
        this.jwtDecoder = jwtDecoder;
        this.allowedOrigins = Arrays.stream(allowedOrigins).map(String::trim).filter(o -> !o.isEmpty())
                .toArray(String[]::new);
        this.userConverter = new JwtUserConverter(userRepository);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Without an Origin header (mobile apps) the handshake is allowed; browsers need a listed origin.
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new JwtConnectInterceptor());
    }

    /**
     * Replaces Spring Security's STOMP CSRF check (bean name it looks up): clients send no cookies, the token is
     * in the CONNECT frame, so there is nothing to forge.
     */
    @Bean(name = "csrfChannelInterceptor")
    public ChannelInterceptor csrfChannelInterceptor() {
        return new ChannelInterceptor() {
        };
    }

    /** On CONNECT: verify the bearer token and make its user the session's principal. */
    class JwtConnectInterceptor implements ChannelInterceptor {

        @Override
        public Message<?> preSend(Message<?> message, MessageChannel channel) {
            StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
            if (accessor == null || accessor.getCommand() != StompCommand.CONNECT) {
                return message;
            }
            String header = accessor.getFirstNativeHeader("Authorization");
            if (header == null || !header.startsWith("Bearer ")) {
                throw new BadCredentialsException(InvalidTokenException.CODE);
            }
            try {
                accessor.setUser(userConverter.convert(jwtDecoder.decode(header.substring("Bearer ".length()))));
            } catch (JwtException e) {
                throw new BadCredentialsException(InvalidTokenException.CODE, e);
            }
            return message;
        }
    }
}
