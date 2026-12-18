# !Quiz

A web platform for schools and universities: **teachers** create and publish quizzes,
**students** take them against the clock and track their progress.

Two parts:
- `backend/` — Java 17, Spring Boot 4 (Web MVC, Data JPA, Security with JWT, Validation, WebSocket/STOMP),
  PostgreSQL. Only a JSON API (`/api/v1`) and the Live WebSocket (`/ws`) — no HTML pages.
- `frontend/` — Vite + React (JavaScript). The web client; a future mobile app can use the same API.

Features:
- eight question types and lesson slides, with optional pictures and an explanation of the answer;
- timed attempts, an attempt limit, shuffling, flashcards for revision;
- own sets of study cards ("term — definition") with import from text and a **Learn** mode;
- classes with assignments that open and close at a set time;
- a question bank, import of questions from a table, and questions and cards made from a Word file;
- statistics for a quiz, a report for every student, and a question analysis: too easy, too hard, the most common
  wrong answer;
- repetition of mistakes: questions answered wrong come back after 1, 3, 7 and 14 days;
- a real-time **Live** mode: together or at one's own pace, with streaks and boosters, also for guests
  without an account;
- password reset by mail, sharing to Google Classroom, installing on a phone, a dark theme.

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
3. Start the backend (needs JDK 17); it listens on http://localhost:8080:
   ```bash
   cd backend
   ./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
   ```
   In IntelliJ IDEA open `backend/pom.xml` as a project (or add it as a Maven project).
4. Start the frontend (needs Node.js 20+) in a second terminal:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
5. Open http://localhost:5173 (the dev server proxies `/api`, `/ws`, `/uploads` and `/images` to the backend).

Hibernate creates the tables itself (`ddl-auto=update`). When the database is empty,
`DataInitializer` adds demo data.

### Running everything with Docker

`docker-compose.yml` starts PostgreSQL, the backend jar and the built frontend behind nginx:

```bash
cp .env.example .env          # then put a long random JWT_SECRET into .env
docker compose up --build
```

Open http://localhost:8081. nginx serves the React app and forwards `/api`, `/ws`, `/uploads`,
`/images` and Swagger to the backend, so the browser sees one origin. The database and uploaded
images live in the `db-data` and `uploads` volumes. Without Docker, `cd backend && ./mvnw package`
builds `target/quiz-*.jar` (`java -jar` it) and `cd frontend && npm run build` builds `dist/`.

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
| `DB_URL` (env) | `jdbc:postgresql://localhost:5432/quizdb` | database address |
| `DB_USERNAME` (env) | `postgres` | database user |
| `DB_PASSWORD` (env) | `postgres` | password of that user |
| `UPLOAD_DIR` (env, `app.upload-dir`) | `uploads` | folder for question images (relative to the working directory; git-ignored) |
| `spring.servlet.multipart.max-file-size` | `5MB` | limit per image |
| `spring.servlet.multipart.max-request-size` | `30MB` | limit for the whole quiz form |
| `server.tomcat.max-swallow-size` | `40MB` | lets the API answer oversized uploads with a JSON error instead of a dropped connection |
| `JWT_SECRET` (env) | dev-only value | key for access tokens, at least 32 characters — **set it outside development** |
| `PUBLIC_URL` (env, `app.public-url`) | `http://localhost:5173` | address of the site, used in the password reset letter |
| `SPRING_MAIL_HOST`, `_PORT`, `_USERNAME`, `_PASSWORD` (env) | not set | mail server for that letter |
| `MAIL_FROM` (env) | empty | sender of the letter |
| `MAIL_LOG_LINKS` (env) | `true` | without a mail server, write the reset link to the log — **set to `false` outside development**, the link opens the account |
| `CORS_ALLOWED_ORIGINS` (env) | `http://localhost:5173` | browser origins allowed to call the API and open `/ws` |

## Question types

| Type | Options | Correct |
|---|---|---|
| Single choice | 2–6 | exactly 1 |
| Multiple choice | 2–6 | at least 1, scored all-or-nothing (the selection must match exactly) |
| True / False | 2 fixed: True, False | exactly 1 |
| Fill in the blank | accepted answers | the typed text equals one of them (case and extra spaces do not matter) |
| Ordering | items in the right order | the whole order must match |
| Matching | pairs | every pair must match |
| Poll | options | not scored |
| Open answer | – | not scored, the teacher reads it |
| Slide | title and text | not a question: no timer, not scored |

Images: PNG, JPEG, WEBP or GIF up to 5 MB. Files are stored under a random UUID name in `app.upload-dir`
and served at `/uploads/**` without a token (an `<img>` can't send one; the names can't be guessed).

## Frontend

```bash
cd frontend
npm run dev        # http://localhost:5173, backend must run on 8080
npm run test       # unit and page tests (Vitest, API mocked with MSW)
npm run build      # production build into frontend/dist
```

Translations (ru/kk/en) live only in `frontend/src/i18n/*.json`; edit them there. The backend sends message
keys, and a test checks that every key the frontend or the backend uses exists in all three languages.
See `frontend/README.md` for the layout of `src/`.

## Running a Live demo

Open http://localhost:5173 in three browser sessions that don't share local storage, for example a normal
window, an incognito window and a second browser (tabs of one browser share the sign-in).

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

The lobby also shows a **QR code**: a phone camera opens the game at once. Phones cannot open `localhost`, so for
a demo start the frontend with `npm run dev:lan` and open the site on the teacher's computer by the **Network**
address that Vite prints (same Wi-Fi; Windows may ask to let Node through the firewall).

In the lobby the teacher can switch on **At one's own pace** (players move on by themselves, the teacher sees
everyone's progress; the score counts the whole quiz) and **Bonuses**: +50 points per correct answer in a row
(up to +200), and "points ×2" and "50/50" once per game each.

Students without an account open the link from the lobby (`/join?pin=…`), and enter a name. Such a guest can only
play Live games.

Reloading a page or losing the connection is fine: the client reconnects and asks the server for the
current state. A student who joins mid-question plays from the next one. **End session** stops the game
early (results so far are saved).

## Installing on a phone and Google Classroom

The production build is an installable web app: over HTTPS (or on localhost) the browser offers
"Add to home screen". Without a connection the app opens and says so; quizzes always need the server.

**Share to Google Classroom** on the quiz edit page opens Classroom's own share page with the link to the quiz.
It needs no keys, but the site must be reachable from the internet. Class lists and grades are not synchronized.

## REST API

Everything the clients do goes through the JSON API under `/api/v1`.

- **Docs:** Swagger UI at http://localhost:8080/swagger-ui.html (OpenAPI JSON: `/v3/api-docs`).
- **Login:** `POST /api/v1/auth/login` with `{"email", "password", "language"}` returns `accessToken` (15 min),
  `refreshToken` (30 days) and the user. Send `Authorization: Bearer <accessToken>`; renew with
  `POST /api/v1/auth/refresh`, end with `POST /api/v1/auth/logout`.
- **Errors:** `{"status", "code", "args", "fieldErrors": [{"field", "code", "args"}]}`, where `code` is a message key
  that the client translates (see `frontend/src/i18n/`).
- **Saving a quiz:** `multipart/form-data` with part `quiz` (JSON) and optional files `image-<question index>`.
- **Copying a quiz:** `POST /api/v1/quizzes/{id}/copy` (author only) makes a draft with a new join code
  and its own copies of the uploaded images.
- **Deleting a quiz:** `DELETE /api/v1/quizzes/{id}` (author only, 204). A quiz that students already took
  (attempts or Live games) is kept: 409 `error.quiz.hasAttempts`, so nobody loses results.
- **Catalog:** `GET /api/v1/quizzes?categoryId=&q=&page=0&size=12` returns
  `{items, page, size, totalItems, totalPages}`; `q` searches the title and description, `size` is at most 50.
- **Quiz options:** `shuffleQuestions` gives every attempt its own order of questions and answers
  (seeded by the attempt id, so a reload keeps it; Live games keep the authored order). `maxAttempts`
  (1–100, empty = no limit) caps the attempts one student may start; Live games do not count, and an
  unfinished attempt can always be resumed. Over the limit: 409 `error.quiz.noAttemptsLeft`.
- **Profile:** `PUT /api/v1/me/name` changes the name; `POST /api/v1/me/password` with
  `currentPassword` and `newPassword` changes the password, signs out every other device (all refresh
  tokens are revoked) and returns a fresh token pair for the current one.
- **Classes:** `/api/v1/classes` (create, list, details), `POST /api/v1/classes/join` with the class code,
  `POST /api/v1/classes/{id}/assignments` with `quizId`, `opensAt`, `dueAt`. An assigned private quiz
  opens for the class without its code.
- **Question bank:** `GET /api/v1/questions?q=&own=` finds questions of one's own and public quizzes.
- **Leaving the page (student):** `POST /api/v1/attempts/{id}/left` counts that the student switched to another tab or
  app during an attempt; the teacher sees the count in the report, the leaderboard and the list of attempts.
  In a Live game the player sends `/app/live/{id}/left`; the host gets `/topic/live/{id}/away` and the count is kept in
  the attempt saved after the game.
- **Search:** `GET /api/v1/search?q=` (two letters or more) finds quizzes, card sets and classes by name; each user
  gets only what they may open: their own quizzes and sets, the public ones, and their classes. The site shows it at `/search`.
- **Profile look:** a cover colour, a status line, "about me" and an own picture instead of the avatar (Profile
  page). Everyone signed in can open `/users/:id`: the cover, about, and that person's public quizzes and card sets;
  quiz authors in the catalog link there.
- **Statistics in Excel:** "Download Excel" on the statistics page builds an .xlsx in the browser with four sheets
  (summary, leaderboard, hardest questions, every attempt): real numbers, percentages, m:ss times and dates, a frozen
  header row with filters.
- **Printing (teacher):** `/quizzes/{id}/print` on the site lays the quiz out for paper with an answer key on its own
  page; it prints or saves as PDF, and the browser itself writes a .docx (text only) from the same lines.
- **Popular quizzes:** `GET /api/v1/quizzes/popular?limit=10` gives the published public quizzes that were finished
  most often, each with the number of finished attempts (`plays`).
- **Flashcards:** `GET /api/v1/quizzes/{id}/cards`, only when the author allowed them, because they show the answers.
- **Question analysis:** `GET /api/v1/statistics/quizzes/{quizId}/questions?period=` gives the author the difficulty of
  every question (from 5 answers: 90% correct and more is too easy, 40% and less too hard), how often each option was
  picked and the most common wrong answer.
- **Repeating mistakes (student):** `GET /api/v1/review` gives the next due question without its answer,
  `POST /api/v1/review` checks an answer. A correct one moves the question on, a wrong one starts it over; a question
  that is not due gets 409 `error.review.notDue`.
- **Card sets (both roles):** `/api/v1/card-sets` lists, creates, changes and deletes one's own sets. A set marked
  `shared` is public: everyone finds it in `GET /api/v1/card-sets/catalog?q=&page=&size=` and can learn it; only the
  owner changes it.
- **Learn mode:** `GET /api/v1/card-sets/{id}/learn` gives the next question, `POST` checks the answer, `DELETE` starts
  over. A term is first chosen among options, then typed from memory; a mistake sends the card back to the start.
  Seven cards are learned at a time.
- **Word import (both roles):** `POST /api/v1/import/word` (part `file`, .docx up to 5 MB) returns the questions and
  definitions found in the document. Nothing is saved: the client
  adds them to the open quiz or card set, where they can be corrected. The search works by rules,
  without AI: numbered questions with lettered answers, the right one marked with `*` or `+`, formatting, "Answer: B"
  or a key at the end; "term — definition" lines and two-column tables become cards, and three or more definitions
  also become questions. The file is read with the JDK only (zip + XML, DTDs forbidden, 10 MB of XML at most).
- **Student report:** `GET /api/v1/statistics/attempts/{id}` gives the author the answers of one attempt.
- **Password reset:** `POST /api/v1/auth/forgot-password` always answers 204, so it does not tell who has an
  account; `POST /api/v1/auth/reset-password` with the token from the letter works once within an hour and
  signs the user out everywhere.
- **Guests:** `POST /api/v1/auth/guest` with `pin`, `nickname`, `avatar`, `language` returns tokens for Live only.
- **Live:** create / join with `/api/v1/live/...`, then STOMP over a plain WebSocket at `/ws` with
  `Authorization: Bearer <accessToken>` in the CONNECT frame.
  Both sides send STOMP heartbeats every 10 s, so a connection that died silently is noticed.
- **Public without a token:** `/api/v1/auth/**`, `/uploads/**`, `/images/demo/**`, Swagger, the `/ws` handshake.
  Any other path outside `/api` is denied.

## Tests

```bash
cd backend && ./mvnw test        # no PostgreSQL needed (in-memory H2)
cd frontend && npm run test
```

Backend:
- unit tests (Mockito): scoring, timeouts, join code generation, draft/publish rules, validation per
  question type, `isCorrect` for every type (multiple choice: an extra or a missing option is wrong),
  author checks, and the leaderboard (equal score → faster time ranks higher);
- `FileStorageService`: non-images are rejected, files get UUID names;
- `LiveSessionService`: points formula (instant ≈ 1000, last second ≈ 500, wrong = 0), duplicate and
  late answers are rejected, a student can't control the session, leaderboard ordering;
- API tests (`@SpringBootTest` + MockMvc): tokens (issue, refresh with rotation, logout), 401/403 as JSON,
  role rules, quiz builder with images and size limits, taking quizzes (correct answers never leak), statistics;
- `LiveApiWebSocketIntegrationTest` (random port + `WebSocketStompClient`): REST create/join, STOMP on `/ws`
  with the token, a full round with reveal and leaderboard, ending stores a Live attempt; no token → rejected.

Frontend: API client and token refresh, every page, the Live reducers, and the translation dictionaries.

## Structure

```
backend/src/main/java/kz/iitu/quiz/
  api/         REST controllers by area (auth, me, quiz, attempt, stats, live) + ApiExceptionHandler
  security/    ApiSecurityConfig (the only security chain), JWT and refresh tokens, ApiWebSocketConfig (/ws),
               OpenApiConfig
  config/      WebSocketConfig (broker, Live timers), WebSocketSecurityConfig (STOMP role rules),
               WebConfig (/uploads), DataInitializer, AppUserDetails (principal), AppConfig (Clock)
  controller/  LiveSocketController (STOMP @MessageMapping)
  service/     UserService, QuizService, AttemptService, StatisticsService, JoinCodeGenerator,
               AnswerChecker (isCorrect), FileStorageService, LiveSessionService, LiveMessenger
  repository/  Spring Data JPA; statistics aggregates use JPQL queries
  entity/      User, Category, Quiz, Question, AnswerOption, Attempt, AttemptAnswer,
               LiveSession, LiveParticipant, LiveAnswer (+ Role, QuizStatus, QuestionType, LiveStatus)
  dto/         forms and response DTOs
  exception/   NotFoundException, AccessDeniedException, FormValidationException, ConflictException, …
backend/src/main/resources/static/images/demo/   pictures of the demo quizzes
frontend/      React client, see frontend/README.md
```

## Key rules

- Correct answers are never sent to a client before a quiz ends. Answers are checked only on the server.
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
