# !Quiz

A web platform for schools and universities: **teachers** create and publish quizzes,
**students** take them against the clock and track their progress.

Stack: Java 17, Spring Boot 4 (Web MVC, Data JPA, Security, Validation, WebSocket/STOMP), Thymeleaf,
PostgreSQL, plain HTML/CSS/JavaScript (STOMP.js + SockJS from a CDN for Live mode).

Features: quizzes with three question types (single choice, multiple choice, true/false), optional images
in questions, timed attempts, statistics, and a real-time **Live** mode.

## Running it

1. Install PostgreSQL and create the database:
   ```sql
   CREATE DATABASE quizdb;
   ```
2. Set the password of the `postgres` user (the default is `postgres`):
   ```powershell
   $env:DB_PASSWORD = "your_password"      # PowerShell
   ```
   ```bash
   export DB_PASSWORD=your_password        # bash
   ```
   In IntelliJ IDEA: Run → Edit Configurations → Environment variables → `DB_PASSWORD=...`.
3. Start the app (the Spring Boot project lives in `backend/`; it needs JDK 17):
   ```bash
   cd backend
   ./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
   ```
   In IntelliJ IDEA open `backend/pom.xml` as a project (or add it as a Maven project).
4. Open http://localhost:8080

Hibernate creates the tables itself (`ddl-auto=update`). When the database is empty,
`DataInitializer` adds demo data.

### Demo accounts (password `password123`)

| Role    | Email              |
|---------|--------------------|
| Teacher | `teacher@quiz.kz`  |
| Student | `student1@quiz.kz` |
| Student | `student2@quiz.kz` |

Join codes for the demo quizzes: `100001` (Algebra), `100002` (Java), `100003` (History).
The teacher also owns a **Live demo** quiz (5 questions of all types, one with a picture).

### Settings (`application.properties`)

| Property | Default | Meaning |
|---|---|---|
| `DB_PASSWORD` (env) | `postgres` | password of the `postgres` user |
| `app.upload-dir` | `uploads` | folder for question images (relative to the working directory; git-ignored) |
| `spring.servlet.multipart.max-file-size` | `5MB` | limit per image |
| `spring.servlet.multipart.max-request-size` | `30MB` | limit for the whole quiz form |
| `server.tomcat.max-swallow-size` | `40MB` | lets the app show a friendly error instead of a dropped connection for oversized uploads |

## Question types

| Type | Options | Correct |
|---|---|---|
| Single choice | 2–6 | exactly 1 |
| Multiple choice | 2–6 | at least 1, scored all-or-nothing (the selection must match exactly) |
| True / False | 2 fixed: True, False | exactly 1 |

Images: PNG, JPEG, WEBP or GIF up to 5 MB. Files are stored under a random UUID name in `app.upload-dir`
and served at `/uploads/**` to signed-in users only.

## Frontend (React)

The new client lives in `frontend/` (Vite + React + TypeScript). It talks to the backend only through
the JSON API `/api/v1` and the Live WebSocket `/ws-api`, the same way a future mobile app will.
The old Thymeleaf pages on http://localhost:8080 keep working until they are removed.

Needs Node.js 20+. The backend must be running on port 8080 (the dev server proxies `/api`, `/uploads`
and `/ws-api` to it).

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173
npm run test       # unit and page tests (Vitest, API mocked with MSW)
npm run build      # type check + production build into frontend/dist
npm run i18n       # after editing backend/src/main/resources/i18n/messages_*.properties
```

Translations (ru/kk/en) are generated from the backend's `messages_*.properties` into
`frontend/src/i18n/*.json`, so both clients use the same keys. See `frontend/README.md` for the layout.

## Running a Live demo

You need three browser sessions that don't share cookies or local storage, for example a normal window,
an incognito window and a second browser. This works the same on the old pages (port 8080) and in the
React client (port 5173).

1. **Teacher** (`teacher@quiz.kz`): on the Dashboard, find **Live demo** and click **▶ Start live**
   (or use **Start live** on the quiz edit page). The lobby shows a 6-digit **PIN**.
2. **Student 1** (`student1@quiz.kz`) and **Student 2** (`student2@quiz.kz`): Dashboard → **Join live** →
   enter the PIN. Their names pop up in the teacher's lobby.
3. Teacher clicks **Start**. Everyone sees the same question and timer. Single choice and True/False
   answers are sent on click; multiple choice needs **Submit**.
4. When time runs out or everyone has answered, the reveal shows the correct answer, how many picked each
   option and the leaderboard (correct answer = 500–1000 points; faster is more). Teacher clicks
   **Next question**, and after the last question **Finish**.
5. The podium appears. Each student's game is saved as an attempt marked **Live** in *My Attempts*
   and counted in *Statistics*.

Reloading a page or losing the connection is fine: the client reconnects and asks the server for the
current state. A student who joins mid-question plays from the next one. **End session** stops the game
early (results so far are saved).

## REST API

The backend also serves a JSON API under `/api/v1` for the upcoming React frontend and a future mobile app
(the Thymeleaf pages keep working meanwhile).

- **Docs:** Swagger UI at http://localhost:8080/swagger-ui.html (OpenAPI JSON: `/v3/api-docs`).
- **Login:** `POST /api/v1/auth/login` with `{"email", "password", "language"}` returns `accessToken` (15 min),
  `refreshToken` (30 days) and the user. Send `Authorization: Bearer <accessToken>`; renew with
  `POST /api/v1/auth/refresh`, end with `POST /api/v1/auth/logout`.
- **Errors:** `{"status", "code", "args", "fieldErrors": [{"field", "code", "args"}]}`, where `code` is a key from
  `i18n/messages*.properties` that the client translates.
- **Saving a quiz:** `multipart/form-data` with part `quiz` (JSON) and optional files `image-<question index>`.
- **Live:** create / join with `/api/v1/live/...`, then STOMP over a plain WebSocket at `/ws-api` with
  `Authorization: Bearer <accessToken>` in the CONNECT frame.
- **Settings:** `JWT_SECRET` (at least 32 characters — set it outside development) and `CORS_ALLOWED_ORIGINS`
  (default `http://localhost:5173`, the Vite dev server).

## Tests

```bash
cd backend
./mvnw test
```

Frontend tests: `cd frontend && npm run test`.

The tests don't need PostgreSQL (the WebSocket test uses an in-memory H2 database). They cover:
- unit tests (Mockito): scoring, timeouts, join code generation, draft/publish rules, validation per
  question type, `isCorrect` for every type (multiple choice: an extra or a missing option is wrong),
  author checks, and the leaderboard (equal score → faster time ranks higher);
- `FileStorageService`: non-images are rejected, files get UUID names;
- `LiveSessionService`: points formula (instant ≈ 1000, last second ≈ 500, wrong = 0), duplicate and
  late answers are rejected, a student can't control the session, leaderboard ordering;
- `@WebMvcTest` with Spring Security: a STUDENT gets 403 on `/quizzes/new` and `/statistics`,
  and an anonymous user is redirected to `/login`;
- `LiveWebSocketIntegrationTest` (`@SpringBootTest` on a random port + `WebSocketStompClient`): the host
  starts a session, a student joins and answers, a reveal with the leaderboard arrives, and ending the
  session stores a Live attempt.

## Structure

```
config/      SecurityConfig, WebSocketConfig, WebSocketSecurityConfig, WebConfig (/uploads),
             UploadSizeLimitFilter, DataInitializer, AppUserDetails (principal), AppConfig (Clock)
controller/  Auth, Dashboard, Quiz (builder + join), Attempt (taking, result, my attempts), Statistics,
             Live (HTTP pages), LiveSocket (STOMP @MessageMapping)
service/     UserService, QuizService, AttemptService, StatisticsService, JoinCodeGenerator,
             AnswerChecker (isCorrect), FileStorageService, LiveSessionService, LiveMessenger
repository/  Spring Data JPA; statistics aggregates use JPQL queries
entity/      User, Category, Quiz, Question, AnswerOption, Attempt, AttemptAnswer,
             LiveSession, LiveParticipant, LiveAnswer (+ Role, QuizStatus, QuestionType, LiveStatus)
dto/         forms and view DTOs
exception/   NotFoundException, AccessDeniedException, FormValidationException, GlobalExceptionHandler
templates/   Thymeleaf (fragments/layout.html holds the shared head and navbar), error/403, error/404
static/      css/style.css (design system), js/*.js (live-common, live-host, live-player for Live mode),
             images/demo/
```

## Key rules

- Correct answers are never sent to the browser before a quiz ends. Answers are checked only on the server.
- The attempt state (which question is current and when it was shown) is stored in the database,
  so refreshing the page does not reset the timer. The server also checks the time limit
  (+3 s grace); an answer after the deadline counts as empty.
- **Exit quiz** leaves the attempt unfinished. Unfinished attempts lower the completion rate.
- A private quiz can be opened only with its code. After the first attempt, a retry works without the code.
- A question that students have already answered can't be deleted from a quiz, but it can be edited.
- Live mode: the server measures the answer time (`now − questionStartedAt`) and ignores client clocks.
  Answers after the timer or outside the question phase are rejected, and only one answer per question
  is accepted. Correct options are sent only in the reveal message. Each STOMP message is checked by role
  (WebSocket security) and again in the service (host of this session / participant of this session).
