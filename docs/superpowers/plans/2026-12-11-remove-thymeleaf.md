# Удаление Thymeleaf (часть 3 из 3) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Бэкенд становится чистым API: без серверных страниц, form login, сессий и SockJS. Live-эндпоинт называется `/ws`, переводы живут только во фронтенде.

**Architecture:** Одна цепочка Spring Security (stateless, JWT) на всё приложение. Один STOMP-эндпоинт `/ws` (обычный WebSocket, токен в CONNECT). Демо-картинки остаются статикой `/images/demo/**`. Словари `frontend/src/i18n/{ru,kk,en}.json` становятся источником; проверки из `MessagesConsistencyTest` переезжают в Vitest.

**Tech Stack:** Java 17, Spring Boot 4.2, Spring Security (oauth2 resource server), STOMP; фронтенд — Vite, React, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-11-backend-frontend-split-design.md` (разделы «Live (WebSocket)», «Языки», «Что удаляется в конце», «Тесты», этап 8 «Порядка работ»).

## Global Constraints

- API `/api/v1/**`, формат ошибок `{status, code, args, fieldErrors}`, адреса STOMP (`/app/live/...`, `/topic/live/...`, `/user/queue/live/...`) и правила ролей не меняются.
- Live-эндпоинт — `/ws`, обычный WebSocket без SockJS, `Authorization: Bearer …` в CONNECT; без Origin (мобильные клиенты) — разрешено, браузеры — только из `app.cors.allowed-origins`.
- Ни одной HTML-страницы на бэкенде; неизвестный путь вне API — JSON-ответ (401/403/404), не редирект на `/login`.
- Остаются открытыми без токена: `/api/v1/auth/**`, `/uploads/**`, `/images/demo/**`, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`, `/ws`, `/error`.
- Существующие строки БД с `imageUrl = /images/demo/triangle.png` продолжают показывать картинку.
- Каждая задача: `cd backend; ./mvnw -q test` и `cd frontend; npm run test; npm run build` зелёные, затем коммит.

## Review Focus

1. **Старый адрес страницы** (`GET /dashboard`, `GET /login`, `POST /login`) без токена → JSON 401, без редиректа и без HTML. Тест в Task 1.
2. **Демо-картинка из старых данных** `GET /images/demo/triangle.png` без токена → 200 `image/png`; через Vite тоже (прокси `/images`). Тест в Task 1, проверка в Task 4.
3. **Слишком большая загрузка** после удаления `UploadSizeLimitFilter` → по-прежнему JSON 413 `error.upload.tooLarge` (существующий `QuizUploadLimitTest` остаётся зелёным).
4. **Ошибки валидации без MessageSource** (`I18nConfig` удалён) → код поля `validation.*` и аргументы `@Size` `[min, max]` не меняются. Тест в Task 3.
5. **Старый SockJS-путь** `GET /ws/info` → не 200 (SockJS больше нет); CONNECT на `/ws` без токена и с мусорным токеном отклоняется. Тест в Task 2.

---

### Task 1: Убрать серверные страницы и form login

**Files:**
- Delete: `backend/src/main/java/kz/iitu/quiz/controller/{AttemptController,AuthController,DashboardController,LiveController,QuizController,StatisticsController}.java` (`LiveSocketController` остаётся), `config/SecurityConfig.java`, `config/I18nConfig.java`, `config/UploadSizeLimitFilter.java`, `exception/GlobalExceptionHandler.java`, `i18n/{AppLocaleResolver,LanguageChangeInterceptor,LanguageAwareLoginSuccessHandler,Messages,I18nHelper,Plural}.java`, `backend/src/main/resources/templates/`, `backend/src/main/resources/static/css/`, `backend/src/main/resources/static/js/`.
- Delete tests: `controller/SecurityAccessTest.java`, `controller/LocalizationWebTest.java`, `i18n/TemplateHardcodedTextTest.java`, `i18n/PluralAndLocaleTest.java`.
- Modify: `security/ApiSecurityConfig.java` — единственная цепочка; `api/error/ApiExceptionHandler.java` — `isSizeLimit(Throwable)` переезжает сюда как private static; `pom.xml` — убрать `spring-boot-starter-thymeleaf`, `thymeleaf-extras-springsecurity6`, `spring-boot-starter-thymeleaf-test`; `application.properties` — убрать `spring.thymeleaf.*`; `service/UserService.java` — комментарий про LanguageAwareLoginSuccessHandler.
- Keep: `static/images/demo/` (демо-картинки), `i18n/SupportedLanguage.java` (нужен `UserService`), `AppUserDetails`, `FormValidationException`, `RegisterForm`, `TakeState`.
- Test: `security/ApiSecurityTest.java`

**Interfaces:**
- Produces: бин `PasswordEncoder` (BCrypt) в `ApiSecurityConfig` (раньше был в `SecurityConfig`); цепочка без `securityMatcher`.

- [ ] **Step 1: Write the failing tests** в `ApiSecurityTest`:
  - `oldPageUrlsAnswer401JsonWithoutRedirect` — `GET /dashboard`, `GET /login`, `POST /login` без токена → 401, `Content-Type` JSON, нет заголовка `Location`.
  - `publicResourcesNeedNoToken` — `GET /images/demo/triangle.png` → 200, `image/png`; `GET /v3/api-docs` → 200.
  - `unknownPathWithTokenIsNotAPage` — `GET /quizzes/new` с валидным токеном учителя → 403 или 404 JSON, не 200.
- [ ] **Step 2: Run** `./mvnw -q test -Dtest=ApiSecurityTest` — Expected: FAIL (сейчас `/dashboard` редиректит на `/login`).
- [ ] **Step 3: Implement.** Удалить файлы из списка; в `ApiSecurityConfig`: убрать `securityMatcher("/api/**")`, добавить `permitAll` для открытых путей из Global Constraints, `/api/**` — правила как сейчас, `anyRequest().denyAll()` (будущий контроллер вне `/api` не окажется открытым случайно), `PasswordEncoder` бин. `@Order` больше не нужен.
- [ ] **Step 4: Run** `./mvnw -q test` — Expected: всё зелёное (кроме удалённых тестов), включая `QuizUploadLimitTest` (Review Focus 3). Проверить `grep -rn "thymeleaf\|Thymeleaf\|GlobalExceptionHandler\|UploadSizeLimitFilter" backend/src` — пусто (кроме `LiveWebSocketIntegrationTest`, его убирает Task 2).
- [ ] **Step 5: Удалить осиротевшие классы:** DTO и хелперы, на которые после шага 3 нет ни одной ссылки (`grep -rlw <Class> backend/src`), — удалить; повторить `./mvnw -q test`.
- [ ] **Step 6: Commit** — `refactor(backend): remove Thymeleaf pages and form login`

### Task 2: Live на `/ws` без SockJS

**Files:**
- Modify: `config/WebSocketConfig.java` — без `registerStompEndpoints` (брокер и `liveTaskScheduler` остаются); `security/ApiWebSocketConfig.java` — эндпоинт `/ws`, `JwtConnectInterceptor` для каждого CONNECT, без `MarkApiSession`/`isApiSession`; бин `csrfChannelInterceptor` — пропускает всё (cookie нет — подделывать нечего); `config/WebSocketSecurityConfig.java` — комментарий (CSRF больше не проверяется).
- Delete: `backend/src/test/java/kz/iitu/quiz/LiveWebSocketIntegrationTest.java` (после переноса проверки ниже).
- Modify: `frontend/src/live/useLiveSocket.ts` (`/ws-api` → `/ws`), `frontend/vite.config.ts` (прокси `/ws` вместо `/ws-api`, плюс `/images`).
- Test: `backend/src/test/java/kz/iitu/quiz/LiveApiWebSocketIntegrationTest.java`

- [ ] **Step 1: Write the failing tests** в `LiveApiWebSocketIntegrationTest`: все подключения на `/ws`; в `hostAndStudentPlayOverJwt` после `/end` — у студента сохранена попытка с признаком Live (перенос из старого теста: «finishing the session stores a Live attempt»); новый `sockJsInfoIsGone` — `GET /ws/info` → не 200.
- [ ] **Step 2: Run** `./mvnw -q test -Dtest=LiveApiWebSocketIntegrationTest` — Expected: FAIL (на `/ws` сейчас SockJS с CSRF).
- [ ] **Step 3: Implement** изменения конфигов; удалить старый тест; фронтенд — путь и прокси.
- [ ] **Step 4: Run** `./mvnw -q test`, `npm run test`, `npm run build` — Expected: PASS; `grep -rn "ws-api\|SockJS\|withSockJS" backend frontend/src` — пусто.
- [ ] **Step 5: Commit** — `refactor: live endpoint /ws without SockJS`

### Task 3: Переводы только во фронтенде

**Files:**
- Delete: `backend/src/main/resources/i18n/` (все `messages*.properties`), `backend/src/test/java/kz/iitu/quiz/i18n/MessagesConsistencyTest.java`, `frontend/scripts/convert-messages.mjs`, скрипт `i18n` в `frontend/package.json`.
- Modify: `application.properties` — убрать `spring.messages.*`.
- Create: `frontend/src/i18n/dictionaries.test.ts`.
- Test: `backend/src/test/java/kz/iitu/quiz/api/error/ApiExceptionHandlerTest.java` (или `QuizApiControllerTest`) — Review Focus 4.

- [ ] **Step 1: Write the tests** — `dictionaries.test.ts` повторяет проверки `MessagesConsistencyTest` на JSON: одинаковые ключи в ru/kk/en; нет пустых значений; плейсхолдеры `{0}`, `{1}`… совпадают с `en`; у каждого `plural.*` есть `.one`/`.many`, а в ru ещё `.few`; нет ASCII-апострофа `'` там, где его не было в исходных файлах; каждый ключ, на который ссылается код, есть в словаре — `t('…')`/`tp('…')` в `frontend/src` и коды в Java `backend/src/main/java` (те же регулярные выражения, что в Java-тесте: строки `"validation.…" "error.…" "live.error.…" "dashboard.…" "quiz.…" "common.…" "auth.…"` и шаблоны `{validation.…}`; динамические префиксы, оканчивающиеся на `.`, пропускаются). Бэкенд: тест, что невалидный квиз (пустой заголовок, слишком длинный текст) даёт `validation.*`-коды и `[min, max]` в args.
- [ ] **Step 2: Run** `npm run test -- src/i18n` — Expected: PASS на текущих данных (тест переносится, а не пишется под новое поведение: сначала проверить, что он ловит ошибку, временно удалив ключ из `kk.json` → FAIL, вернуть). Бэкенд-тест — PASS сейчас.
- [ ] **Step 3: Implement** удаление; `./mvnw -q test` — бэкенд-тест из шага 1 должен остаться зелёным без `messages*.properties` (Review Focus 4).
- [ ] **Step 4: Run** `./mvnw -q test`, `npm run test`, `npm run build` — Expected: PASS.
- [ ] **Step 5: Commit** — `refactor: translations live only in the frontend`

### Task 4: Документация и проверка

**Files:**
- Modify: корневой `README.md` — стек (без Thymeleaf/SockJS), запуск бэкенда и фронтенда, демо-аккаунты, Live-демо через `http://localhost:5173`, тесты, структура `backend/` (без `templates/`, `controller/` страниц) и `frontend/`; `frontend/README.md` — словари теперь источник, редактировать JSON напрямую; спека — пометка «этап 8 выполнен».

- [ ] **Step 1:** `./mvnw -q test`, `npm run test`, `npm run build` — PASS.
- [ ] **Step 2: Проверка в браузере** (бэкенд + `npm run dev`, демо-данные): вход учителя и студента, Dashboard, прохождение квиза, конструктор с картинкой, статистика, полная Live-игра хост + игрок на `/ws` с перезагрузкой страницы игрока; демо-квиз «Live demo» показывает картинку треугольника (Review Focus 2); `http://localhost:8080/dashboard` — JSON 401, не страница; Swagger открывается.
- [ ] **Step 3: Commit** — `docs: backend is API-only`
