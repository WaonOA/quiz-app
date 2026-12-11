package kz.iitu.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP message broker for Live sessions. The endpoint {@code /ws} and its token check are in ApiWebSocketConfig.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    public static final String LIVE_SCHEDULER = "liveTaskScheduler";

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Heartbeats every 10 s both ways: a connection that died silently is noticed and the client reconnects.
        registry.enableSimpleBroker("/topic", "/queue")
                .setHeartbeatValue(new long[]{10_000, 10_000})
                .setTaskScheduler(heartbeatScheduler());
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    /** Sends and checks STOMP heartbeats; kept apart from the Live timers. */
    @Bean
    public ThreadPoolTaskScheduler heartbeatScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("ws-heartbeat-");
        return scheduler;
    }

        /** Runs Live question timers (auto-reveal when the time is up). */
    @Bean(name = LIVE_SCHEDULER)
    public ThreadPoolTaskScheduler liveTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("live-timer-");
        scheduler.setRemoveOnCancelPolicy(true);
        return scheduler;
    }
}
