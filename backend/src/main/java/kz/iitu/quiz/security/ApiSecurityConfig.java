package kz.iitu.quiz.security;

import jakarta.servlet.http.HttpServletResponse;
import kz.iitu.quiz.api.error.ApiError;
import kz.iitu.quiz.repository.UserRepository;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;

/**
 * The only security chain: stateless, bearer JWT, no CSRF (no cookies), errors as {@link ApiError} JSON.
 * Public: auth endpoints, images, API docs and the Live WebSocket handshake (its CONNECT frame carries the token).
 * Everything else outside {@code /api} is denied, so a controller added there is never open by accident.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class ApiSecurityConfig {

    @Bean
    public JwtDecoder jwtDecoder(JwtService jwtService) {
        return jwtService.decoder();
    }

    /** Browser origins allowed to call the API ({@code app.cors.allowed-origins}); none = same origin only. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins:}") List<String> origins) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> allowed = origins.stream().map(String::trim).filter(o -> !o.isEmpty()).toList();
        if (!allowed.isEmpty()) {
            CorsConfiguration config = new CorsConfiguration();
            config.setAllowedOrigins(allowed);
            config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
            config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
            config.setMaxAge(3600L);
            source.registerCorsConfiguration("/api/**", config);
        }
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, UserRepository userRepository,
                                                      JsonMapper jsonMapper) throws Exception {
        JwtUserConverter jwtUserConverter = new JwtUserConverter(userRepository);
        http
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/uploads/**", "/images/demo/**", "/ws", "/error").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        // teacher area
                        .requestMatchers("/api/v1/quizzes/mine", "/api/v1/quizzes/new-form", "/api/v1/quizzes/*/edit")
                        .hasRole("TEACHER")
                        .requestMatchers("/api/v1/questions").hasRole("TEACHER")
                        .requestMatchers("/api/v1/statistics", "/api/v1/statistics/**").hasRole("TEACHER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/quizzes").hasRole("TEACHER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/quizzes/*/copy").hasRole("TEACHER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/live/join").hasRole("STUDENT")
                        .requestMatchers("/api/v1/live/*/player").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/v1/live").hasRole("TEACHER")
                        .requestMatchers("/api/v1/live/*/host").hasRole("TEACHER")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/quizzes/*").hasRole("TEACHER")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/quizzes/*").hasRole("TEACHER")
                        // classes: students list, join and leave them, everything else is the teacher's
                        .requestMatchers(HttpMethod.POST, "/api/v1/classes/join").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/classes/*/membership").hasRole("STUDENT")
                        .requestMatchers("/api/v1/assignments").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/classes").authenticated()
                        .requestMatchers("/api/v1/classes", "/api/v1/classes/**").hasRole("TEACHER")
                        // student area
                        .requestMatchers(HttpMethod.POST, "/api/v1/quizzes/join").hasRole("STUDENT")
                        .requestMatchers("/api/v1/quizzes/*/take", "/api/v1/attempts", "/api/v1/attempts/**",
                                "/api/v1/review")
                        .hasRole("STUDENT")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(rs -> rs
                        .bearerTokenResolver(bearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtUserConverter))
                        .authenticationEntryPoint((req, res, ex) ->
                                write(res, jsonMapper, ApiError.of(HttpStatus.UNAUTHORIZED, InvalidTokenException.CODE)))
                        .accessDeniedHandler((req, res, ex) ->
                                write(res, jsonMapper, ApiError.of(HttpStatus.FORBIDDEN, "error.403.text"))))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                write(res, jsonMapper, ApiError.of(HttpStatus.UNAUTHORIZED, InvalidTokenException.CODE)))
                        .accessDeniedHandler((req, res, ex) ->
                                write(res, jsonMapper, ApiError.of(HttpStatus.FORBIDDEN, "error.403.text"))));
        return http.build();
    }

    /** Public auth endpoints ignore the Authorization header, so a stale access token can't block a refresh. */
    static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();
        return request -> request.getRequestURI().startsWith(request.getContextPath() + "/api/v1/auth/")
                ? null : header.resolve(request);
    }

    static void write(HttpServletResponse response, JsonMapper jsonMapper, ApiError error) throws IOException {
        response.setStatus(error.status());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getOutputStream(), error);
    }
}
