package kz.iitu.quiz.security;

import kz.iitu.quiz.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.messaging.web.csrf.XorCsrfChannelInterceptor;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Arrays;
import java.util.Map;

/**
 * STOMP endpoint for API clients: {@code /ws-api}, plain WebSocket (no SockJS), authenticated by the access token
 * in the CONNECT frame instead of the HTTP session. Runs before Spring Security's channel interceptors
 * (which use {@code HIGHEST_PRECEDENCE + 100}), so the role rules of WebSocketSecurityConfig see the JWT user.
 * The page endpoint {@code /ws} (SockJS, session cookie, CSRF token) is unchanged.
 */
@Configuration
@Order(Ordered.HIGHEST_PRECEDENCE + 99)
public class ApiWebSocketConfig implements WebSocketMessageBrokerConfigurer {

    static final String API_SESSION = "kz.iitu.quiz.apiWebSocket";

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
        registry.addEndpoint("/ws-api").setAllowedOriginPatterns(allowedOrigins).addInterceptors(new MarkApiSession());
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new JwtConnectInterceptor());
    }

    /**
     * Replaces Spring Security's STOMP CSRF check (bean name it looks up): API sessions carry no cookies, so there
     * is nothing to forge; page sessions keep the usual check.
     */
    @Bean(name = "csrfChannelInterceptor")
    public ChannelInterceptor csrfChannelInterceptor() {
        ChannelInterceptor pages = new XorCsrfChannelInterceptor();
        return new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                return isApiSession(message) ? message : pages.preSend(message, channel);
            }
        };
    }

    static boolean isApiSession(Message<?> message) {
        Map<String, Object> attributes = SimpMessageHeaderAccessor.getSessionAttributes(message.getHeaders());
        return attributes != null && Boolean.TRUE.equals(attributes.get(API_SESSION));
    }

    /** Remembers that the WebSocket was opened at /ws-api. */
    static class MarkApiSession implements HandshakeInterceptor {

        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler wsHandler, Map<String, Object> attributes) {
            attributes.put(API_SESSION, Boolean.TRUE);
            return true;
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Exception exception) {
        }
    }

    /** On CONNECT of an API session: verify the bearer token and make its user the session's principal. */
    class JwtConnectInterceptor implements ChannelInterceptor {

        @Override
        public Message<?> preSend(Message<?> message, MessageChannel channel) {
            StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
            if (accessor == null || accessor.getCommand() != StompCommand.CONNECT || !isApiSession(message)) {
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
