package kz.iitu.quiz.config;

import kz.iitu.quiz.i18n.LanguageAwareLoginSuccessHandler;
import kz.iitu.quiz.service.UserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    /** Applies the user's saved interface language right after login. */
    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler(LocaleResolver localeResolver,
                                                            ObjectProvider<UserService> userService) {
        return new LanguageAwareLoginSuccessHandler(localeResolver, userService);
    }

    /** Pages (Thymeleaf, form login). The REST API has its own chain with @Order(1) in ApiSecurityConfig. */
    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   SecurityContextRepository securityContextRepository,
                                                   AuthenticationSuccessHandler loginSuccessHandler) throws Exception {
        http
                .securityContext(ctx -> ctx.securityContextRepository(securityContextRepository))
                .authorizeHttpRequests(auth -> auth
                        // API WebSocket: authenticated by the token in the STOMP CONNECT frame (ApiWebSocketConfig)
                        .requestMatchers("/ws-api", "/ws-api/**").permitAll()
                        // question images have random UUID names; <img> can't send a bearer token
                        .requestMatchers("/uploads/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/register", "/login", "/error", "/error/**",
                                "/css/**", "/js/**", "/images/**", "/favicon.ico").permitAll()
                        // teacher area
                        .requestMatchers("/quizzes/new", "/quizzes/*/edit", "/statistics", "/statistics/**").hasRole("TEACHER")
                        .requestMatchers("/live/start/**", "/live/*/host").hasRole("TEACHER")
                        .requestMatchers("/live/join", "/live/*/play").hasRole("STUDENT")
                        .requestMatchers("/ws/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/quizzes/join").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/quizzes", "/quizzes/*").hasRole("TEACHER")
                        // student area
                        .requestMatchers("/quizzes/*/take", "/attempts", "/attempts/**").hasRole("STUDENT")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler(loginSuccessHandler)
                        .failureUrl("/login?error")
                        .permitAll())
                // SockJS fallback transports POST to /ws/**; CSRF for WebSocket is checked on STOMP CONNECT instead.
                .csrf(csrf -> csrf.ignoringRequestMatchers("/ws/**"))
                // SockJS iframe transport needs same-origin framing.
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .permitAll());
        return http.build();
    }
}
