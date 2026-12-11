package kz.iitu.quiz.service;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StompLiveMessenger implements LiveMessenger {

    private final SimpMessagingTemplate template;

    @Override
    public void broadcast(Long sessionId, String topic, Object payload) {
        template.convertAndSend("/topic/live/" + sessionId + "/" + topic, payload);
    }

    @Override
    public void toUser(String username, String queue, Object payload) {
        template.convertAndSendToUser(username, "/queue/live/" + queue, payload);
    }
}
