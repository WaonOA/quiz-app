package kz.iitu.quiz;

import kz.iitu.quiz.entity.Attempt;
import kz.iitu.quiz.repository.AttemptRepository;
import org.springframework.beans.factory.annotation.Autowired;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live mode for API clients (web SPA, mobile): REST to create / join the session, then STOMP over a plain
 * WebSocket at /ws with the access token in the CONNECT frame — no cookies, no CSRF.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LiveApiWebSocketIntegrationTest {

    private static final long TIMEOUT = 10;

    @LocalServerPort
    int port;

    @Autowired
    AttemptRepository attemptRepository;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<StompSession> sessions = new ArrayList<>();

    @AfterEach
    void disconnect() {
        sessions.forEach(s -> {
            if (s.isConnected()) {
                s.disconnect();
            }
        });
    }

    @Test
    void hostAndStudentPlayOverJwt() throws Exception {
        String teacher = login("teacher@quiz.kz");
        String student = login("student2@quiz.kz");

        String mine = send("GET", "/api/v1/quizzes/mine", teacher, null).body();
        Number quizId = JsonPath.<List<Number>>read(mine, "$[?(@.title == 'Live demo')].id").get(0);
        HttpResponse<String> started = send("POST", "/api/v1/live?quizId=" + quizId, teacher, null);
        assertThat(started.statusCode()).isEqualTo(200);
        Number sessionId = JsonPath.read(started.body(), "$.sessionId");
        String hostInfo = send("GET", "/api/v1/live/" + sessionId + "/host", teacher, null).body();
        String pin = JsonPath.read(hostInfo, "$.pin");
        assertThat(pin).matches("\\d{6}");

        HttpResponse<String> joined = send("POST", "/api/v1/live/join", student, "{\"pin\":\"" + pin + "\"}");
        assertThat(joined.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<Number>read(joined.body(), "$.sessionId").longValue()).isEqualTo(sessionId.longValue());
        HttpResponse<String> playerInfo = send("GET", "/api/v1/live/" + sessionId + "/player", student, null);
        assertThat(playerInfo.statusCode()).isEqualTo(200);
        assertThat(JsonPath.<String>read(playerInfo.body(), "$.quizTitle")).isEqualTo("Live demo");

        StompSession host = connect(teacher);
        StompSession player = connect(student);
        BlockingQueue<Map<String, Object>> lobby = subscribe(host, "/topic/live/" + sessionId + "/lobby");
        BlockingQueue<Map<String, Object>> question = subscribe(player, "/topic/live/" + sessionId + "/question");
        BlockingQueue<Map<String, Object>> reveal = subscribe(player, "/topic/live/" + sessionId + "/reveal");
        BlockingQueue<Map<String, Object>> finished = subscribe(player, "/topic/live/" + sessionId + "/finished");
        // personal queues: only work if the STOMP principal is the same user (by email) LiveSessionService sends to
        BlockingQueue<Map<String, Object>> state = subscribe(player, "/user/queue/live/state");
        BlockingQueue<Map<String, Object>> ack = subscribe(player, "/user/queue/live/answer-ack");
        BlockingQueue<Map<String, Object>> result = subscribe(player, "/user/queue/live/result");
        Thread.sleep(300);

        player.send("/app/live/" + sessionId + "/join", Map.of());
        assertThat(poll(lobby, "lobby").get("count")).isEqualTo(1);
        assertThat(poll(state, "state").get("status")).isEqualTo("LOBBY");

        host.send("/app/live/" + sessionId + "/start", Map.of());
        Map<String, Object> q = poll(question, "question");
        assertThat(q.toString()).doesNotContain("correct");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> options = (List<Map<String, Object>>) q.get("options");
        player.send("/app/live/" + sessionId + "/answer",
                Map.of("questionId", q.get("questionId"), "optionIds", List.of(options.get(0).get("id"))));
        assertThat(poll(ack, "ack").get("status")).isEqualTo("RECEIVED");
        assertThat((List<?>) poll(reveal, "reveal").get("leaderboard")).hasSize(1);
        assertThat(poll(result, "result").get("answered")).isEqualTo(true);

        long liveAttemptsBefore = liveAttempts().size();
        host.send("/app/live/" + sessionId + "/end", Map.of());
        assertThat((List<?>) poll(finished, "finished").get("leaderboard")).hasSize(1);
        // Ending the session stores the student's game as a completed Live attempt with the one answer.
        List<Attempt> live = liveAttempts();
        assertThat(live).hasSize((int) liveAttemptsBefore + 1);
        Attempt stored = live.get(live.size() - 1);
        assertThat(stored.isCompleted()).isTrue();
        assertThat(stored.getCorrectCount() + stored.getIncorrectCount()).isEqualTo(1);
    }

    @Test
    void aGuestPlaysByPinAtOwnPace() throws Exception {
        String teacher = login("teacher@quiz.kz");
        String mine = send("GET", "/api/v1/quizzes/mine", teacher, null).body();
        Number quizId = JsonPath.<List<Number>>read(mine, "$[?(@.title == 'Live demo')].id").get(0);
        Number sessionId = JsonPath.read(send("POST", "/api/v1/live?quizId=" + quizId, teacher, null).body(), "$.sessionId");
        String hostInfo = send("GET", "/api/v1/live/" + sessionId + "/host", teacher, null).body();
        String pin = JsonPath.read(hostInfo, "$.pin");
        int total = JsonPath.read(hostInfo, "$.totalQuestions");

        String unknown = pin.equals("000000") ? "000001" : "000000";
        assertThat(send("POST", "/api/v1/auth/guest", null, guest(unknown, "Aru")).statusCode()).isEqualTo(404);
        assertThat(send("POST", "/api/v1/auth/guest", null, guest(pin, " ")).statusCode()).isEqualTo(400);
        HttpResponse<String> guest = send("POST", "/api/v1/auth/guest", null, guest(pin, "Aru"));
        assertThat(guest.statusCode()).isEqualTo(201);
        assertThat(JsonPath.<Boolean>read(guest.body(), "$.user.guest")).isTrue();
        assertThat(JsonPath.<String>read(guest.body(), "$.user.role")).isEqualTo("STUDENT");

        StompSession host = connect(teacher);
        StompSession player = connect("Bearer " + JsonPath.read(guest.body(), "$.accessToken"));
        BlockingQueue<Map<String, Object>> pace = subscribe(host, "/topic/live/" + sessionId + "/pace");
        BlockingQueue<Map<String, Object>> broadcast = subscribe(player, "/topic/live/" + sessionId + "/question");
        BlockingQueue<Map<String, Object>> question = subscribe(player, "/user/queue/live/question");
        BlockingQueue<Map<String, Object>> reveal = subscribe(player, "/user/queue/live/reveal");
        BlockingQueue<Map<String, Object>> state = subscribe(player, "/user/queue/live/state");
        Thread.sleep(300);
        player.send("/app/live/" + sessionId + "/join", Map.of());
        assertThat(poll(state, "state").get("status")).isEqualTo("LOBBY");
        assertThat(send("POST", "/api/v1/auth/guest", null, guest(pin, "ARU")).body()).contains("validation.nickname.taken");

        host.send("/app/live/" + sessionId + "/start", Map.of("selfPaced", true));
        assertThat(((List<?>) poll(pace, "pace").get("entries"))).hasSize(1);
        for (int i = 0; i < total; i++) {
            Map<String, Object> q = poll(question, "question");
            assertThat(q.get("index")).isEqualTo(i);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> options = (List<Map<String, Object>>) q.get("options");
            player.send("/app/live/" + sessionId + "/answer",
                    Map.of("questionId", q.get("questionId"), "optionIds", List.of(options.get(0).get("id"))));
            assertThat(poll(reveal, "reveal").get("index")).isEqualTo(i);
            assertThat(poll(pace, "pace").get("finished")).isEqualTo(i == total - 1 ? 1 : 0);
            player.send("/app/live/" + sessionId + "/advance", Map.of());
        }
        assertThat(poll(state, "state").get("status")).isEqualTo("DONE");
        assertThat(broadcast).isEmpty();
        host.send("/app/live/" + sessionId + "/end", Map.of());
    }

    private static String guest(String pin, String nickname) {
        return "{\"pin\":\"" + pin + "\",\"nickname\":\"" + nickname + "\",\"language\":\"en\"}";
    }

    @Test
    void sockJsIsGone() throws Exception {
        assertThat(send("GET", "/ws/info", null, null).statusCode()).isNotEqualTo(200);
    }

    private List<Attempt> liveAttempts() {
        return attemptRepository.findAll().stream().filter(Attempt::isLive)
                .sorted(java.util.Comparator.comparing(Attempt::getId)).toList();
    }

    @Test
    void studentCannotControlTheGame() throws Exception {
        String teacher = login("teacher@quiz.kz");
        String mine = send("GET", "/api/v1/quizzes/mine", teacher, null).body();
        Number quizId = JsonPath.<List<Number>>read(mine, "$[?(@.title == 'Live demo')].id").get(0);
        Number sessionId = JsonPath.read(send("POST", "/api/v1/live?quizId=" + quizId, teacher, null).body(), "$.sessionId");

        StompSession intruder = connect(login("student1@quiz.kz"));
        intruder.send("/app/live/" + sessionId + "/start", Map.of());
        for (int i = 0; i < 50 && intruder.isConnected(); i++) {
            Thread.sleep(100);
        }
        assertThat(intruder.isConnected()).isFalse();
    }

    @Test
    void studentCannotStartASessionOverRest() throws Exception {
        assertThat(send("POST", "/api/v1/live?quizId=1", login("student1@quiz.kz"), null).statusCode()).isEqualTo(403);
    }

    /** Heartbeats let both sides notice a connection that died silently (Wi-Fi gone, laptop asleep). */
    @Test
    void theServerAgreesToHeartbeats() throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
        StompHeaders connect = new StompHeaders();
        connect.add("Authorization", login("student1@quiz.kz"));
        connect.setHeartbeat(new long[]{10000, 10000});
        org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler beats =
                new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler();
        beats.initialize();
        client.setTaskScheduler(beats);
        java.util.concurrent.CompletableFuture<long[]> agreed = new java.util.concurrent.CompletableFuture<>();
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(),
                connect, new StompSessionHandlerAdapter() {
                    @Override
                    public void afterConnected(StompSession s, StompHeaders connected) {
                        agreed.complete(connected.getHeartbeat());
                    }
                }).get(TIMEOUT, TimeUnit.SECONDS);
        sessions.add(session);
        long[] heartbeat = agreed.get(TIMEOUT, TimeUnit.SECONDS);
        assertThat(heartbeat[0]).as("server sends heartbeats").isPositive();
        assertThat(heartbeat[1]).as("server expects heartbeats").isPositive();
    }

    @Test
    void connectWithoutTokenIsRejected() {
        assertThatThrownBy(() -> connect(null)).isInstanceOf(Exception.class);
    }

    @Test
    void connectWithInvalidTokenIsRejected() {
        assertThatThrownBy(() -> connect("Bearer not-a-jwt")).isInstanceOf(Exception.class);
    }

    // ---------------------------------------------------------------- helpers

    private String login(String email) throws Exception {
        HttpResponse<String> response = send("POST", "/api/v1/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"password123\"}");
        assertThat(response.statusCode()).isEqualTo(200);
        return "Bearer " + JsonPath.read(response.body(), "$.accessToken");
    }

    private HttpResponse<String> send(String method, String path, String authorization, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json))
                .header("Content-Type", "application/json");
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private StompSession connect(String authorization) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
        StompHeaders connect = new StompHeaders();
        if (authorization != null) {
            connect.add("Authorization", authorization);
        }
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(),
                connect, new StompSessionHandlerAdapter() {
                }).get(TIMEOUT, TimeUnit.SECONDS);
        sessions.add(session);
        return session;
    }

    private static BlockingQueue<Map<String, Object>> subscribe(StompSession session, String destination) {
        BlockingQueue<Map<String, Object>> queue = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.add((Map<String, Object>) payload);
            }
        });
        return queue;
    }

    private static Map<String, Object> poll(BlockingQueue<Map<String, Object>> queue, String what) throws InterruptedException {
        Map<String, Object> message = queue.poll(TIMEOUT, TimeUnit.SECONDS);
        assertThat(message).as("expected a '%s' message", what).isNotNull();
        return message;
    }
}
