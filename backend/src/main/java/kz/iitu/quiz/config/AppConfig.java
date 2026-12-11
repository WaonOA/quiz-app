package kz.iitu.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class AppConfig {

    /** Injected into services so that time-dependent logic (timers, periods) is testable. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
