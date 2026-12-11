# Backend REST API (часть 1 из 3) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Перенести проект в `backend/` и добавить к нему полный JSON API `/api/v1/**` с JWT-входом и Live по WebSocket с токеном, не ломая текущий Thymeleaf-сайт.

**Architecture:** Новые `@RestController` в пакете `kz.iitu.quiz.api` вызывают существующие сервисы. Отдельная stateless-цепочка Spring Security (`@Order(1)`, `securityMatcher("/api/**")`) проверяет JWT; старая цепочка с form login остаётся для страниц до части 3. Live получает второй STOMP-эндпоинт `/ws-api` (обычный WebSocket, токен в CONNECT), старый `/ws` с SockJS не трогается.

**Tech Stack:** Java 17, Spring Boot 4.2 (Jackson 3, `tools.jackson.*`), Spring Security OAuth2 Resource Server (Nimbus JWT, HS256), Spring Data JPA, PostgreSQL, H2 для интеграционных тестов, springdoc-openapi.

**Spec:** `docs/superpowers/specs/2026-12-11-backend-frontend-split-design.md`

Части 2 (React-фронтенд) и 3 (удаление Thymeleaf) — отдельные планы, пишутся после этой.

## Global Constraints

- Java 17, Spring Boot 4.2.0, Maven. Сборка: `JAVA_HOME=C:\Users\oaibe\.jdks\openjdk-17.0.2` (в PATH Java 8 — не годится).
- Все пути API начинаются с `/api/v1`. Только JSON (кроме multipart-сохранения квиза).
- Сущности JPA наружу не отдаются — только DTO / record.
- Правильные ответы никогда не попадают в ответы для студента до завершения попытки.
- Ошибки — единый JSON `{status, code, args, fieldErrors:[{field, code, args}]}`; `code` — ключ из `i18n/messages*.properties`, текст бэкенд не переводит.
- Access-токен 15 минут, `sub` = id пользователя, claim `role`. Refresh-токен — случайная строка, 30 дней, в БД только SHA-256 хеш, ротация с окном 30 секунд.
- Секрет `JWT_SECRET` из окружения; dev-значение по умолчанию в `application.properties` (≥ 32 байт).
- `/uploads/**` — без авторизации.
- Старые страницы и их тесты продолжают работать до части 3.
- Каждая задача заканчивается зелёным `mvnw test` и коммитом.

## Review Focus

1. **Просроченный или поддельный access-токен** → 401 `{code:"auth.token.invalid"}`, а не 500 и не редирект на `/login`. Тест в Task 4.
2. **Повторное использование refresh-токена после окна 30 с** → 401 и отзыв всей цепочки этого пользователя (признак кражи). Тест в Task 4.
3. **Студент открывает чужую попытку / учитель — чужой квиз** → 403 с кодом `error.attempt.notYours` / `error.quiz.notAuthor`, без данных. Тесты в Task 7 и Task 6.
4. **Картинка больше 5 МБ в multipart-сохранении** → 413 JSON `{code:"quiz.builder.uploadTooLarge", args:[5]}`, а не редирект. Тест в Task 6.
5. **Неподдерживаемый язык в `PATCH /me` или `register`** (`"de"`, `null`) → игнорируется, 200, язык не меняется. Тест в Task 5.

---

### Task 1: Первый коммит текущего состояния

**Files:** только git.

- [ ] **Step 1:** Проверить, что `.gitignore` исключает `target/`, `.idea`, `uploads/` (уже так). Run: `git status --short` — в списке нет `target/`.
- [ ] **Step 2:** Убедиться, что текущие тесты проходят. Run: `$env:JAVA_HOME="C:\Users\oaibe\.jdks\openjdk-17.0.2"; .\mvnw.cmd -q test` — Expected: BUILD SUCCESS. Если какие-то тесты падают уже сейчас — записать их имена в описание коммита, не чинить.
- [ ] **Step 3: Commit**

```bash
git add -A
git commit -m "chore: initial commit of the Thymeleaf version"
git tag thymeleaf-baseline
```

### Task 2: Перенос в `backend/`

**Files:**
- Move: `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/`, `src/`, `HELP.md` → `backend/`
- Modify: `.gitignore` (пути `backend/target/`, `backend/uploads/`), `README.md` (команды запуска из `backend/`)
- Stay in root: `README.md`, `PROMPT.md`, `docs/`, `.editorconfig`, `.gitattributes`

- [ ] **Step 1:** `git mv` перечисленные файлы в `backend/`. Папку `uploads/` (не в git) перенести обычным перемещением в `backend/uploads/`.
- [ ] **Step 2:** Run: `cd backend; .\mvnw.cmd -q test` — Expected: BUILD SUCCESS, те же тесты, что в Task 1.
- [ ] **Step 3:** В README: «Запуск бэкенда: `cd backend` → `mvnw.cmd spring-boot:run`». IntelliJ: открыть `backend/pom.xml` как проект.
- [ ] **Step 4: Commit** — `git commit -m "chore: move the Spring Boot app into backend/"`

### Task 3: Единый формат ошибок API

**Files:**
- Create: `backend/src/main/java/kz/iitu/quiz/api/error/ApiError.java`, `ApiExceptionHandler.java`
- Test: `backend/src/test/java/kz/iitu/quiz/api/error/ApiExceptionHandlerTest.java`

**Interfaces:**
- Produces:
  - `record ApiError(int status, String code, List<Object> args, List<FieldError> fieldErrors)` с вложенным `record FieldError(String field, String code, List<Object> args)`; фабрики `ApiError.of(HttpStatus, String code, Object... args)`.
  - `@RestControllerAdvice(basePackages = "kz.iitu.quiz.api") class ApiExceptionHandler` — действует только на API, старый `GlobalExceptionHandler` не трогается (ограничить его `@ControllerAdvice(basePackages = "kz.iitu.quiz.controller")`).

Сопоставление:

| Исключение | Статус | code |
|---|---|---|
| `NotFoundException`, `NoResourceFoundException`, `MethodArgumentTypeMismatchException` | 404 | из `MessageCode` или `error.404.text` |
| `kz.iitu.quiz.exception.AccessDeniedException`, Spring `AccessDeniedException` | 403 | из `MessageCode` или `error.403.text` |
| `FormValidationException` | 400 | `validation.form.fixFields` + `fieldErrors` из `getErrors()` |
| `MethodArgumentNotValidException` (Bean Validation) | 400 | `validation.form.fixFields` + `fieldErrors` |
| `ConflictException`, `IllegalStateException` | 409 | из `MessageCode` или `error.generic.text` |
| `MaxUploadSizeExceededException` | 413 | `quiz.builder.uploadTooLarge`, args `[5]` |
| прочее | 500 | `error.generic.text` (стек — только в лог) |

Ключ из Bean Validation: валидатор уже подставил текст, поэтому ключ брать из шаблона — `fieldError.unwrap(ConstraintViolation.class).getMessageTemplate()` (`{validation.title.required}`) без фигурных скобок; args — атрибуты ограничения `min` / `max` / `value`, если есть.

- [ ] **Step 1: Write the failing tests** — `@WebMvcTest` с тестовым контроллером `@RestController` в пакете `kz.iitu.quiz.api` (внутри теста), который бросает каждое исключение:
  - `notFoundReturns404WithCode`: `status().isNotFound()`, `jsonPath("$.code").value("error.quiz.notFound")`.
  - `formValidationReturnsFieldErrors`: бросает `new FormValidationException("email", "validation.email.taken")` → 400, `$.code == "validation.form.fixFields"`, `$.fieldErrors[0].field == "email"`, `$.fieldErrors[0].code == "validation.email.taken"`.
  - `beanValidationReturnsRawKey`: POST `{}` в метод с `@Valid @RequestBody RegisterForm` → 400, в `$.fieldErrors` есть `{field:"email", code:"validation.email.required"}`.
  - `unexpectedErrorHidesDetails`: бросает `RuntimeException("secret")` → 500, `$.code == "error.generic.text"`, тело не содержит `secret`.
- [ ] **Step 2:** Run: `.\mvnw.cmd -q test -Dtest=ApiExceptionHandlerTest` — Expected: FAIL (классов нет).
- [ ] **Step 3:** Реализовать `ApiError` и `ApiExceptionHandler` по таблице.
- [ ] **Step 4:** Run тот же тест и весь `.\mvnw.cmd -q test` — Expected: PASS.
- [ ] **Step 5: Commit** — `feat(api): unified JSON error format`

### Task 4: JWT и refresh-токены

**Files:**
- Modify: `backend/pom.xml` — стартер OAuth2 Resource Server (в Boot 4: `spring-boot-starter-security-oauth2-resource-server`; если артефакт не найден — `spring-boot-starter-oauth2-resource-server`)
- Modify: `backend/src/main/resources/application.properties` — `app.jwt.secret=${JWT_SECRET:<dev-строка ≥ 32 символов>}`, `app.jwt.access-ttl=15m`, `app.jwt.refresh-ttl=30d`, `app.jwt.refresh-grace=30s`
- Create: `backend/src/main/java/kz/iitu/quiz/security/JwtProperties.java`, `JwtService.java`, `RefreshToken.java` (entity), `RefreshTokenRepository.java`, `RefreshTokenService.java`, `ApiSecurityConfig.java`, `JwtUserConverter.java`
- Modify: `config/SecurityConfig.java` — существующую цепочку пометить `@Order(2)`
- Test: `backend/src/test/java/kz/iitu/quiz/security/JwtServiceTest.java`, `RefreshTokenServiceTest.java`, `ApiSecurityTest.java`

**Interfaces:**
- Produces:
  - `@ConfigurationProperties("app.jwt") record JwtProperties(String secret, Duration accessTtl, Duration refreshTtl, Duration refreshGrace)`
  - `JwtService.issueAccessToken(AppUserDetails user): String`; бин `JwtDecoder` (Nimbus, HS256 с тем же ключом).
  - `record TokenPair(String accessToken, String refreshToken, long expiresInSeconds)` в `kz.iitu.quiz.security`.
  - `RefreshTokenService.issue(Long userId): String` (сырой токен; в БД — хеш), `RefreshTokenService.rotate(String rawToken): Rotation` где `record Rotation(Long userId, String newRawToken)`, `RefreshTokenService.revoke(String rawToken): void`. Бросает `InvalidTokenException implements MessageCode` с кодом `auth.token.invalid` (→ 401 в `ApiExceptionHandler`).
  - Сущность `RefreshToken` (таблица `refresh_tokens`): `id`, `userId`, `tokenHash` (unique), `expiresAt`, `revokedAt` (nullable), `rotatedAt` (nullable). Сырой токен не хранится. Для окна 30 с: при повторном `rotate` уже заменённого токена в пределах `refreshGrace` выдаётся **новый** токен, привязанный к той же цепочке (старый «наследник» не отзывается), — так обе вкладки остаются залогинены. После окна — отзыв всех токенов пользователя и `auth.token.invalid`.
  - `JwtUserConverter implements Converter<Jwt, AbstractAuthenticationToken>`: грузит `User` по `sub` → `UsernamePasswordAuthenticationToken(new AppUserDetails(user), jwt, authorities)`. Так `@AuthenticationPrincipal AppUserDetails` работает в API-контроллерах как в старых.
  - `ApiSecurityConfig`: `@Order(1)`, `securityMatcher("/api/**")`, `STATELESS`, CSRF off, `oauth2ResourceServer(jwt → converter)`, `authenticationEntryPoint` и `accessDeniedHandler` пишут `ApiError` (401 `auth.token.invalid`, 403 `error.403.text`). Права по путям — в Task 5–9, здесь: `/api/v1/auth/**` permitAll, остальное authenticated.

- [ ] **Step 1: Write the failing tests**
  - `JwtServiceTest.issuedTokenDecodesWithSubjectAndRole`: decode(issue(teacher id=7)) → `sub == "7"`, `role == "TEACHER"`.
  - `JwtServiceTest.expiredTokenIsRejected`: токен с `accessTtl = -1s` → `JwtDecoder.decode` бросает `JwtException`.
  - `RefreshTokenServiceTest` (`@DataJpaTest` + H2):
    - `rotateReturnsNewTokenAndOldOneStopsWorkingAfterGrace` — `rotate(t1)` → `t2`; часы (`Clock` бин, подменяемый в тесте) +31 с; `rotate(t1)` → `InvalidTokenException`; после этого `rotate(t2)` тоже `InvalidTokenException` (вся цепочка отозвана).
    - `reuseWithinGraceSucceeds` — `rotate(t1)` дважды в пределах 30 с → обе успешны.
    - `revokedTokenIsRejected`, `expiredTokenIsRejected` (+31 день).
    - `rawTokenIsNotStored` — в таблице нет строки с `tokenHash == t1`.
  - `ApiSecurityTest` (`@SpringBootTest` + MockMvc, H2): `GET /api/v1/me` без токена → 401 `$.code == "auth.token.invalid"`; с просроченным токеном → 401 тот же код; с валидным — не 401 (эндпоинта ещё нет → 404 JSON); `GET /dashboard` без входа по-прежнему редирект на `/login`.
- [ ] **Step 2:** Run: `.\mvnw.cmd -q test -Dtest="JwtServiceTest,RefreshTokenServiceTest,ApiSecurityTest"` — Expected: FAIL.
- [ ] **Step 3:** Реализовать классы выше. Хеш — SHA-256 hex; сырой токен — 32 случайных байта (`SecureRandom`) в base64url. Сервисам, работающим со временем, внедрять `java.time.Clock` (добавить бин `Clock.systemUTC()` в `AppConfig`).
- [ ] **Step 4:** Run те же тесты и весь набор — Expected: PASS.
- [ ] **Step 5: Commit** — `feat(api): JWT authentication with rotating refresh tokens`

### Task 5: Auth и профиль

**Files:**
- Create: `api/auth/AuthApiController.java`, `api/auth/LoginRequest.java`, `api/auth/RegisterRequest.java`, `api/auth/RefreshRequest.java`, `api/auth/AuthResponse.java`, `api/me/MeApiController.java`, `api/me/MeResponse.java`, `api/me/UpdateMeRequest.java`
- Modify: `service/UserService.java` — `authenticate(String email, String password): AppUserDetails` (бросает `InvalidCredentialsException` с кодом `auth.login.error` → 401), `getMe(Long id)`
- Test: `api/auth/AuthApiControllerTest.java`, `api/me/MeApiControllerTest.java`

**Interfaces:**
- Consumes: `JwtService`, `RefreshTokenService`, `TokenPair` (Task 4); `ApiError` (Task 3).
- Produces (JSON):
  - `POST /api/v1/auth/register` body `RegisterRequest{fullName, email, password, role, language?}` (валидация как в `RegisterForm`) → 201 `AuthResponse{accessToken, refreshToken, expiresIn, user: MeResponse}`
  - `POST /api/v1/auth/login` body `{email, password, language?}` → 200 `AuthResponse`. Язык: если у пользователя сохранённого нет и `language` поддерживается — сохранить; в ответе всегда сохранённый (как `LanguageAwareLoginSuccessHandler`).
  - `POST /api/v1/auth/refresh` body `{refreshToken}` → 200 `AuthResponse`
  - `POST /api/v1/auth/logout` body `{refreshToken}` → 204
  - `GET /api/v1/me` → `MeResponse{id, fullName, email, role, language}`
  - `PATCH /api/v1/me` body `{language}` → 200 `MeResponse`

- [ ] **Step 1: Write the failing tests** (`@SpringBootTest` + MockMvc + H2, демо-данные `DataInitializer`):
  - `registerReturnsTokensAndSavesLanguage`: register `{..., role:"STUDENT", language:"kk"}` → 201, `$.accessToken` не пустой, `$.user.language == "kk"`.
  - `registerDuplicateEmail`: email `student1@quiz.kz` → 400, `$.fieldErrors[0].code == "validation.email.taken"`.
  - `loginWrongPassword`: → 401 `$.code == "auth.login.error"`.
  - `loginKeepsSavedLanguage`: у пользователя сохранён `en`, login с `language:"ru"` → `$.user.language == "en"`.
  - `refreshRotates` и `logoutRevokes`: после logout `refresh` → 401.
  - `patchMeIgnoresUnsupportedLanguage`: `{language:"de"}` → 200, язык прежний.
- [ ] **Step 2:** Run: `.\mvnw.cmd -q test -Dtest="AuthApiControllerTest,MeApiControllerTest"` — Expected: FAIL.
- [ ] **Step 3:** Реализовать. Пароль проверять через `PasswordEncoder.matches`; не раскрывать, что именно неверно (email или пароль).
- [ ] **Step 4:** Run тесты и весь набор — PASS.
- [ ] **Step 5: Commit** — `feat(api): auth and profile endpoints`

### Task 6: Квизы (каталог, конструктор, код)

**Files:**
- Create: `api/quiz/QuizApiController.java`, `api/quiz/CategoryApiController.java`, `api/quiz/QuizSaveRequest.java` (JSON-часть), `api/quiz/QuizSavedResponse.java`
- Modify: `service/QuizService.java` — `saveQuiz` принимает файлы отдельно: `saveQuiz(Long quizId, QuizForm form, Map<Integer, MultipartFile> images, Long userId, boolean publish): Long`. Старый `QuizController` вызывает её, собирая `Map` из `QuestionForm.image` (поведение страниц не меняется).
- Modify: `ApiSecurityConfig` — права путей ниже.
- Test: `api/quiz/QuizApiControllerTest.java`; обновить `QuizServiceTest` под новую сигнатуру.

**Interfaces:**
- Produces:
  - `GET /api/v1/categories` → `[{id, name}]` (`name` — ключ `category.*`, как сейчас в шаблонах)
  - `GET /api/v1/quizzes?categoryId=` → `[QuizCardDto]`
  - `GET /api/v1/quizzes/mine` (TEACHER) → `[QuizCardDto]`
  - `GET /api/v1/quizzes/{id}/edit` (TEACHER, автор) → `{quiz: QuizCardDto, form: QuizForm без image}`; `GET /api/v1/quizzes/new-form` → пустой `QuizForm`
  - `POST /api/v1/quizzes?publish=` и `PUT /api/v1/quizzes/{id}?publish=` (TEACHER) — `multipart/form-data`: часть `quiz` (`application/json`, `QuizForm`), файлы `image-{i}` → 200 `{id, joinCode, status}`
  - `POST /api/v1/quizzes/join` (STUDENT) body `{code}` → `{quizId}`; неверный код → 404 с кодом из `NotFoundException`

- [ ] **Step 1: Write the failing tests:**
  - `catalogReturnsOnlyPublishedPublic`: в ответе нет квизов со статусом DRAFT.
  - `studentCannotCreateQuiz`: STUDENT POST `/api/v1/quizzes` → 403.
  - `teacherCannotEditForeignQuiz`: второй учитель → 403 `$.code == "error.quiz.notAuthor"`.
  - `saveWithImageStoresIt`: multipart с `image-0` (PNG 1×1) → 200; `GET .../edit` → `$.form.questions[0].imageUrl` начинается с `/uploads/`.
  - `publishWithoutQuestionsFails`: → 400 с `fieldErrors`.
  - `oversizedImageReturns413`: файл 6 МБ → 413 `$.code == "quiz.builder.uploadTooLarge"`, `$.args[0] == 5`.
  - `joinByCode`: код опубликованного квиза → `$.quizId`.
- [ ] **Step 2:** Run `-Dtest=QuizApiControllerTest` — FAIL.
- [ ] **Step 3:** Реализовать. `UploadSizeLimitFilter.shouldNotFilter` — пропускать `/api/**` (там 413 отдаёт `ApiExceptionHandler`).
- [ ] **Step 4:** Run тесты и весь набор (включая старый `QuizServiceTest`) — PASS.
- [ ] **Step 5: Commit** — `feat(api): quiz catalog, builder and join endpoints`

### Task 7: Прохождение и попытки

**Files:**
- Create: `api/attempt/AttemptApiController.java`, `api/attempt/AnswerRequest.java`, `api/attempt/TakeResponse.java`
- Test: `api/attempt/AttemptApiControllerTest.java`

**Interfaces:**
- Produces (все — STUDENT):
  - `GET /api/v1/quizzes/{id}/take?code=` → `TakeResponse{question: TakeQuestionDto | null, finishedAttemptId: Long | null}`
  - `POST /api/v1/quizzes/{id}/take` body `{attemptId, questionId, optionIds: [Long]}` (пустой список = время вышло) → `SubmitResult{attemptId, quizId, finished}`
  - `POST /api/v1/attempts/{id}/exit` → 204
  - `GET /api/v1/attempts/{id}` → `QuizResultDto`
  - `GET /api/v1/attempts?q=&period=` → `MyAttemptsDto`
- Даты — ISO-8601, длительности — секунды (форматирование на клиенте).

- [ ] **Step 1: Write the failing tests:**
  - `takeNeverExposesCorrectFlag`: тело ответа `GET .../take` не содержит подстрок `"correct"` и `"isCorrect"`.
  - `fullAttemptFlow`: пройти демо-квиз до конца → последний `POST` даёт `finished:true`; `GET /attempts/{id}` → `$.scorePercent` число 0–100.
  - `foreignAttemptForbidden`: `student2` открывает попытку `student1` → 403 `$.code == "error.attempt.notYours"`.
  - `teacherCannotTake`: TEACHER `GET .../take` → 403.
- [ ] **Step 2:** Run — FAIL.
- [ ] **Step 3:** Реализовать (вызовы `AttemptService` как в `AttemptController`).
- [ ] **Step 4:** Run — PASS.
- [ ] **Step 5: Commit** — `feat(api): quiz taking and attempts endpoints`

### Task 8: Статистика

**Files:**
- Create: `api/stats/StatisticsApiController.java`
- Test: `api/stats/StatisticsApiControllerTest.java`

**Interfaces:**
- Produces: `GET /api/v1/statistics?quizId=&period=` (TEACHER) → `StatisticsDto`. Подписи бакетов (`0–20` …) клиент строит сам; если `StatisticsDto` содержит готовый текст — отдавать границы числами.

- [ ] **Step 1: Tests:** `teacherGetsOwnStats` (200, `$.attempts` ≥ 0); `studentForbidden` (403); `foreignQuizForbidden` (403 `error.stats.notAuthor`).
- [ ] **Step 2:** Run — FAIL. **Step 3:** Реализовать. **Step 4:** Run — PASS.
- [ ] **Step 5: Commit** — `feat(api): statistics endpoint`

### Task 9: Live — REST и WebSocket с JWT

**Files:**
- Create: `api/live/LiveApiController.java`, `security/StompJwtInterceptor.java`
- Modify: `config/WebSocketConfig.java` — добавить эндпоинт `/ws-api` без SockJS; `config/WebSocketSecurityConfig.java` — правила те же для обоих эндпоинтов
- Test: `LiveApiWebSocketIntegrationTest.java` (рядом со старым, по его образцу; старый не трогать)

**Interfaces:**
- Consumes: `JwtDecoder`, `JwtUserConverter` (Task 4).
- Produces:
  - `POST /api/v1/live?quizId=` (TEACHER) → `{sessionId}`
  - `GET /api/v1/live/{id}/host` (TEACHER) → `LiveSessionInfo`
  - `POST /api/v1/live/join` (STUDENT) body `{pin}` → `{sessionId}`
  - `GET /api/v1/live/{id}/player` (STUDENT) → `LiveSessionInfo`
  - `StompJwtInterceptor implements ChannelInterceptor`: на CONNECT читает `Authorization: Bearer …`, декодирует, ставит `accessor.setUser(auth)` где principal — `AppUserDetails` (имя = email: `LiveSessionService` шлёт личные сообщения по email). Без/с плохим токеном — отказ CONNECT.
  - CSRF для STOMP: `@EnableWebSocketSecurity` требует CSRF-токен в CONNECT. Для `/ws-api` отключить проверку (свой `ChannelInterceptor` вместо `CsrfChannelInterceptor`, только для сессий, открытых через `/ws-api`; признак — атрибут handshake, выставленный `HandshakeInterceptor` эндпоинта `/ws-api`). Старый `/ws` продолжает требовать CSRF.

- [ ] **Step 1: Write the failing test** `hostAndStudentPlayOverJwt`: логин через `/api/v1/auth/login` для `teacher@quiz.kz` и `student1@quiz.kz`; `POST /api/v1/live?quizId=<Live demo>`; `GET .../host` → PIN; `POST /api/v1/live/join`; STOMP-подключение к `ws://localhost:{port}/ws-api` с заголовком `Authorization`; хост `start`, студент получает вопрос в **личной** очереди `/user/queue/live/...` и отвечает; хост получает reveal с лидербордом. Плюс `connectWithoutTokenIsRejected`.
- [ ] **Step 2:** Run `-Dtest=LiveApiWebSocketIntegrationTest` — FAIL.
- [ ] **Step 3:** Реализовать.
- [ ] **Step 4:** Run этот тест **и** старый `LiveWebSocketIntegrationTest` — оба PASS.
- [ ] **Step 5: Commit** — `feat(api): Live over WebSocket with JWT`

### Task 10: OpenAPI, CORS, открытые картинки, README

**Files:**
- Modify: `backend/pom.xml` — `org.springdoc:springdoc-openapi-starter-webmvc-ui` версии, совместимой с Boot 4.2 (ветка 3.x); если совместимой нет — пропустить и написать `docs/api.md` с таблицей эндпоинтов из спеки.
- Create: `security/CorsConfig.java` — `app.cors.allowed-origins` (список, по умолчанию пустой) для `/api/**` и `/ws-api`
- Modify: `SecurityConfig` — `/uploads/**`, `/swagger-ui/**`, `/v3/api-docs/**` → permitAll
- Modify: `README.md` — раздел «API»: как получить токен, где Swagger
- Test: `ApiSecurityTest` — добавить `uploadsArePublic` (GET существующей картинки без токена → 200), `swaggerIsAvailable` (`/v3/api-docs` → 200, если springdoc подключён)

- [ ] **Step 1:** Написать два теста — FAIL.
- [ ] **Step 2:** Реализовать.
- [ ] **Step 3:** Run весь набор — PASS. Ручная проверка: `mvnw.cmd spring-boot:run`, открыть `http://localhost:8080/swagger-ui.html`, выполнить login → `/me`; старый сайт `http://localhost:8080` по-прежнему работает.
- [ ] **Step 4: Commit** — `feat(api): OpenAPI docs, CORS and public uploads`
