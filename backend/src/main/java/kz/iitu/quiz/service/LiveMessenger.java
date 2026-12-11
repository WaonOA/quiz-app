package kz.iitu.quiz.service;

/** Outgoing Live messages (an interface so LiveSessionService can be unit-tested without a broker). */
public interface LiveMessenger {

    /** Sends to {@code /topic/live/{sessionId}/{topic}}. */
    void broadcast(Long sessionId, String topic, Object payload);

    /** Sends to one user's {@code /user/queue/live/{queue}}; {@code username} is the login email. */
    void toUser(String username, String queue, Object payload);
}
