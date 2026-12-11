package kz.iitu.quiz;

import kz.iitu.quiz.entity.Attempt;
import kz.iitu.quiz.entity.Quiz;
import kz.iitu.quiz.repository.AttemptRepository;
import kz.iitu.quiz.repository.QuizRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full Live round over a real WebSocket: the host starts, a student joins and answers, a reveal with the
 * leaderboard arrives, and finishing the session stores a Live attempt. Uses an in-memory H2 database
 * so the build doesn't need PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:quiz-it;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.upload-dir=target/test-uploads"
})
class LiveWebSocketIntegrationTest {

    private static final long TIMEOUT = 10;

    @LocalServerPort
    int port;

    @Autowired
    QuizRepository quizRepository;

    @Autowired
    AttemptRepository attemptRepository;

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
    void hostStartsStudentAnswersAndRevealArrivesWithLeaderboard() throws Exception {
        Long quizId = quizRepository.findAll().stream()
                .filter(q -> q.getTitle().equals("Live demo")).map(Quiz::getId).findFirst().orElseThrow();

        // --- HTTP: log in, create the session, open the pages (they carry the CSRF token for STOMP CONNECT)
        Browser teacher = new Browser("teacher@quiz.kz");
        Browser student = new Browser("student1@quiz.kz");
        String dashboard = teacher.get("/dashboard").body();
        HttpResponse<String> started = teacher.post("/live/start/" + quizId, Map.of("_csrf", formCsrf(dashboard)));
        String hostUrl = started.headers().firstValue("Location").orElseThrow();
        Long sessionId = Long.valueOf(find(hostUrl, "/live/(\\d+)/host"));
        String hostPage = teacher.get("/live/" + sessionId + "/host").body();
        String pin = find(hostPage, "class=\"pin\">(\\d{6})<");

        String studentDashboard = student.get("/dashboard").body();
        HttpResponse<String> joined = student.post("/live/join", Map.of("_csrf", formCsrf(studentDashboard), "pin", pin));
        assertThat(joined.headers().firstValue("Location").orElseThrow()).endsWith("/live/" + sessionId + "/play");
        String playPage = student.get("/live/" + sessionId + "/play").body();

        // --- WebSocket
        StompSession host = connect(teacher, hostPage);
        StompSession player = connect(student, playPage);

        BlockingQueue<Map<String, Object>> lobby = subscribe(host, "/topic/live/" + sessionId + "/lobby");
        BlockingQueue<Map<String, Object>> hostErrors = subscribe(host, "/user/queue/live/error");
        BlockingQueue<Map<String, Object>> question = subscribe(player, "/topic/live/" + sessionId + "/question");
        BlockingQueue<Map<String, Object>> reveal = subscribe(player, "/topic/live/" + sessionId + "/reveal");
        BlockingQueue<Map<String, Object>> finished = subscribe(player, "/topic/live/" + sessionId + "/finished");
        BlockingQueue<Map<String, Object>> ack = subscribe(player, "/user/queue/live/answer-ack");
        BlockingQueue<Map<String, Object>> result = subscribe(player, "/user/queue/live/result");
        BlockingQueue<Map<String, Object>> state = subscribe(player, "/user/queue/live/state");
        BlockingQueue<Map<String, Object>> playerErrors = subscribe(player, "/user/queue/live/error");
        Thread.sleep(300); // let SUBSCRIBE frames reach the broker

        // student joins → host sees the lobby update, student gets the state
        player.send("/app/live/" + sessionId + "/join", Map.of());
        Map<String, Object> lobbyUpdate = poll(lobby, "lobby");
        assertThat(lobbyUpdate.get("count")).isEqualTo(1);
        assertThat(poll(state, "state").get("status")).isEqualTo("LOBBY");

        // a student may not control the game: the message is refused and that STOMP connection is closed
        StompSession intruder = connect(student, playPage);
        intruder.send("/app/live/" + sessionId + "/start", Map.of());
        for (int i = 0; i < 50 && intruder.isConnected(); i++) {
            Thread.sleep(100);
        }
        assertThat(intruder.isConnected()).isFalse();

        // host starts → question without correct flags
        host.send("/app/live/" + sessionId + "/start", Map.of());
        Map<String, Object> q = poll(question, "question");
        assertThat(q.get("index")).isEqualTo(0);
        assertThat(q.toString()).doesNotContain("correct");
        assertThat(hostErrors).isEmpty();
        assertThat(playerErrors).isEmpty();

        // student answers the first option → ack, then reveal (everyone answered) with the leaderboard
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> options = (List<Map<String, Object>>) q.get("options");
        Number firstOption = (Number) options.get(0).get("id");
        player.send("/app/live/" + sessionId + "/answer",
                Map.of("questionId", q.get("questionId"), "optionIds", List.of(firstOption)));
        assertThat(poll(ack, "ack").get("status")).isEqualTo("RECEIVED");

        Map<String, Object> revealed = poll(reveal, "reveal");
        assertThat((List<?>) revealed.get("correctOptionIds")).isNotEmpty();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> board = (List<Map<String, Object>>) revealed.get("leaderboard");
        assertThat(board).hasSize(1);
        assertThat(board.get(0).get("nickname")).isEqualTo("Dias Student");
        assertThat(board.get(0).get("place")).isEqualTo(1);
        Map<String, Object> personal = poll(result, "result");
        assertThat(personal.get("answered")).isEqualTo(true);
        assertThat(personal.get("place")).isEqualTo(1);

        // answering again is refused (everyone answered, so the question is already revealed)
        player.send("/app/live/" + sessionId + "/answer",
                Map.of("questionId", q.get("questionId"), "optionIds", List.of(firstOption)));
        // errors are message keys, translated by the client in the player's own language
        assertThat(poll(playerErrors, "error").get("code")).isEqualTo("live.error.answersClosed");

        // host ends the session → final leaderboard, and the game is stored as a Live attempt
        host.send("/app/live/" + sessionId + "/end", Map.of());
        Map<String, Object> fin = poll(finished, "finished");
        assertThat((List<?>) fin.get("leaderboard")).hasSize(1);
        List<Attempt> liveAttempts = attemptRepository.findAll().stream().filter(Attempt::isLive).toList();
        assertThat(liveAttempts).hasSize(1);
        assertThat(liveAttempts.get(0).isCompleted()).isTrue();
        assertThat(liveAttempts.get(0).getCorrectCount() + liveAttempts.get(0).getIncorrectCount()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private StompSession connect(Browser browser, String page) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());
        WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
        handshake.add("Cookie", browser.cookieHeader());
        StompHeaders connect = new StompHeaders();
        connect.add(find(page, "data-csrf-header=\"([^\"]+)\""), find(page, "data-csrf-token=\"([^\"]+)\""));
        StompSession session = client.connectAsync("ws://localhost:" + port + "/ws/websocket", handshake, connect,
                new StompSessionHandlerAdapter() {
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

    private static String formCsrf(String html) {
        return find(html, "name=\"_csrf\" value=\"([^\"]+)\"");
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        assertThat(m.find()).as("pattern %s", regex).isTrue();
        return m.group(1);
    }

    /** Minimal browser: keeps cookies, does not follow redirects, logs in with the demo password. */
    private class Browser {

        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        Browser(String email) throws Exception {
            String loginPage = get("/login").body();
            HttpResponse<String> response = post("/login",
                    Map.of("_csrf", formCsrf(loginPage), "email", email, "password", "password123"));
            assertThat(response.headers().firstValue("Location").orElse("")).endsWith("/dashboard");
        }

        HttpResponse<String> get(String path) throws Exception {
            return http.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, Map<String, String> form) throws Exception {
            StringJoiner body = new StringJoiner("&");
            form.forEach((k, v) -> body.add(URLEncoder.encode(k, StandardCharsets.UTF_8) + "="
                    + URLEncoder.encode(v, StandardCharsets.UTF_8)));
            return http.send(HttpRequest.newBuilder(uri(path))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        String cookieHeader() {
            StringJoiner joiner = new StringJoiner("; ");
            cookies.getCookieStore().getCookies().forEach(c -> joiner.add(c.getName() + "=" + c.getValue()));
            return joiner.toString();
        }

        private URI uri(String path) {
            return URI.create("http://localhost:" + port + path);
        }
    }
}
