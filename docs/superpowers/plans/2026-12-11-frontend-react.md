# React frontend (часть 2 из 3) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Отдельное React-приложение в `frontend/`, которое повторяет все экраны и функции текущего Thymeleaf-сайта, работая только через API `/api/v1` и `/ws-api`.

**Architecture:** Vite + React + TypeScript. Тонкий API-клиент на `fetch` с JWT (access в памяти, refresh в `localStorage`, одно общее обновление на все параллельные запросы). Серверное состояние — TanStack Query. Переводы — собственный маленький модуль `t()/tp()` с теми же правилами, что `static/js/i18n.js`, словари — JSON, сконвертированные из `messages_*.properties`. *(Отклонение от спеки, где назван react-i18next: сообщения используют плейсхолдеры `{0}` в стиле MessageFormat и свои плюральные ключи `.one/.few/.many`; свой модуль на ~40 строк повторяет их один в один без переименования 331 ключа.)* Стили — текущий `style.css` как есть, разметка сохраняет его классы. Live — `@stomp/stompjs`.

**Tech Stack:** Node 26, Vite, React 19, TypeScript, React Router 7, TanStack Query 5, @stomp/stompjs 7, Vitest + React Testing Library + jsdom, MSW 2 (мок API в тестах).

**Spec:** `docs/superpowers/specs/2026-12-11-backend-frontend-split-design.md`
**Справочник поведения:** текущие страницы `backend/src/main/resources/templates/*.html` и скрипты `backend/src/main/resources/static/js/*.js` — фронтенд повторяет их поведение и тексты (ключи переводов те же). API — Swagger `http://localhost:8080/swagger-ui.html`.

## Global Constraints

- Всё во `frontend/`; бэкенд не меняется (кроме случаев, явно указанных в задаче).
- Маршруты как у текущего сайта: `/login`, `/register`, `/dashboard`, `/quizzes/new`, `/quizzes/:id/edit`, `/quizzes/:id/take`, `/attempts`, `/attempts/:id`, `/statistics`, `/live/:id/host`, `/live/:id/play`; `/` → `/dashboard`.
- Языки `ru` (по умолчанию), `kk`, `en`. Ни одного видимого текста в компонентах — только `t('ключ')`.
- Плюралы: ru — one / few / many; kk и en — one / many (как `i18n.js`).
- Тексты ошибок API: `t(error.code, ...error.args)`; ошибки полей — под своими полями.
- Правильные ответы не хранятся и не вычисляются на клиенте до результата — клиент только показывает то, что вернул сервер.
- Dev: `npm run dev` на `http://localhost:5173`, Vite проксирует `/api`, `/uploads`, `/ws-api` (ws) на `http://localhost:8080`.
- Каждая задача: `npm run test` и `npm run build` (включает `tsc`) зелёные, затем коммит.
- Адаптивность 360–1440px — как обеспечивает текущий `style.css`.

## Review Focus

1. **Истёк access-токен посреди работы** (несколько запросов одновременно) → ровно один `POST /auth/refresh`, все запросы повторяются и проходят; при неудачном обновлении — выход на `/login` без бесконечного цикла. Тест в Task 3.
2. **Время вопроса вышло, пока студент ничего не выбрал** → отправляется ответ с пустым `optionIds`, переход к следующему вопросу; двойной отправки (таймер + кнопка) нет. Тест в Task 8.
3. **Обновление страницы посреди квиза / Live** → квиз продолжается с текущего вопроса (сервер хранит состояние); Live восстанавливается через `sync`. Тесты в Task 8 и Task 10.
4. **Ошибка валидации конструктора по вложенному полю** (`questions[2].options[1].text`) → сообщение под нужным вариантом нужного вопроса, введённые данные не теряются. Тест в Task 7.
5. **Вставка «12 34 56» или 7+ символов в поле кода** → берутся только цифры, первые 6, по ячейкам. Тест в Task 6.

---

### Task 1: Каркас приложения

**Files:**
- Create: `frontend/` через `npm create vite@latest frontend -- --template react-ts`, затем `package.json` scripts `dev`, `build` (`tsc -b && vite build`), `test` (`vitest run`), `preview`
- Create: `frontend/vite.config.ts` (proxy, vitest: `environment: 'jsdom'`, `setupFiles: ['src/test/setup.ts']`)
- Create: `frontend/src/styles/style.css` — копия `backend/src/main/resources/static/css/style.css` без изменений; шрифт Inter подключить в `index.html` как в `layout.html`
- Create: `frontend/src/test/setup.ts` (`@testing-library/jest-dom`, MSW server start/reset/close), `frontend/src/test/server.ts` (`setupServer()` без обработчиков по умолчанию)
- Modify: корневой `.gitignore` — `frontend/node_modules/`, `frontend/dist/`
- Test: `frontend/src/App.test.tsx`

**Interfaces:**
- Produces: `src/main.tsx` монтирует `<App/>`; `src/App.tsx` — корень, куда Task 3–4 добавят провайдеры и роутер.

- [ ] **Step 1:** Сгенерировать проект, установить зависимости: `react-router`, `@tanstack/react-query`, `@stomp/stompjs`; dev: `vitest`, `jsdom`, `@testing-library/react`, `@testing-library/user-event`, `@testing-library/jest-dom`, `msw`. Удалить демо-файлы шаблона (logo, App.css, assets).
- [ ] **Step 2: Failing test** `App.test.tsx`: `render(<App/>)` → `screen.getByText('Quiz')` внутри элемента с классом `logo` (временная разметка логотипа `<a class="logo"><span>!</span>Quiz</a>`).
- [ ] **Step 3:** Run `npm run test` — FAIL (App ещё демо). **Step 4:** Сделать `App` с логотипом. Run `npm run test` и `npm run build` — PASS.
- [ ] **Step 5: Commit** — `feat(frontend): Vite + React + TypeScript scaffold`

### Task 2: Переводы

**Files:**
- Create: `frontend/scripts/convert-messages.mjs` — читает `../backend/src/main/resources/i18n/messages_{ru,kk,en}.properties` (UTF-8), пишет `src/i18n/{ru,kk,en}.json` (плоский объект ключ → строка, ключи с точками как есть). `package.json`: `"i18n": "node scripts/convert-messages.mjs"`. Сгенерированные JSON коммитятся.
- Create: `frontend/src/i18n/i18n.ts`, `frontend/src/i18n/I18nProvider.tsx`
- Test: `frontend/src/i18n/i18n.test.ts`, `frontend/src/i18n/messages.test.ts`

**Interfaces:**
- Produces:
  - `type Lang = 'ru' | 'kk' | 'en'`; `const LANGS: Lang[]`
  - `format(pattern: string, args: unknown[]): string` — `{0}`, `{1}` как `i18n.js`
  - `pluralForm(lang: Lang, n: number): 'one' | 'few' | 'many'` — алгоритм из `i18n.js`
  - `createT(lang)` → `{ t(key: string, ...args: unknown[]): string; tp(key: string, n: number): string }`; неизвестный ключ → сам ключ + `console.warn`
  - `<I18nProvider>` + `useI18n(): { lang, setLang(l: Lang), t, tp }`. Начальный язык: `localStorage['quiz.lang']` → язык браузера, если поддерживается → `ru`. `setLang` сохраняет в `localStorage` и ставит `document.documentElement.lang`.

- [ ] **Step 1: Failing tests** `i18n.test.ts`:
  - `format('Question {0} of {1}', [2, 5]) === 'Question 2 of 5'`; отсутствующий аргумент оставляет `{1}`.
  - `pluralForm('ru', 1|2|5|11|21|22|25)` → `one, few, many, many, one, few, many`; `pluralForm('kk', 1) === 'one'`, `pluralForm('en', 2) === 'many'`.
  - `createT('ru').tp('plural.questions', 3) === '3 вопроса'`.
  - `createT('en').t('no.such.key') === 'no.such.key'`.
  `messages.test.ts`: множества ключей `ru.json`, `kk.json`, `en.json` равны; ни одно значение не пустое.
- [ ] **Step 2:** Run — FAIL. **Step 3:** Реализовать, выполнить `npm run i18n`. **Step 4:** Run — PASS.
- [ ] **Step 5: Commit** — `feat(frontend): translations with the same keys and plural rules as the site`

### Task 3: API-клиент и вход

**Files:**
- Create: `frontend/src/api/client.ts`, `frontend/src/api/types.ts`, `frontend/src/auth/tokens.ts`, `frontend/src/auth/AuthProvider.tsx`
- Test: `frontend/src/api/client.test.ts`, `frontend/src/auth/AuthProvider.test.tsx`

**Interfaces:**
- Produces:
  - `types.ts` — TS-типы ответов API по Swagger / DTO бэкенда: `Me`, `AuthResponse`, `ApiErrorBody {status, code, args, fieldErrors: {field, code, args}[]}`, `QuizCard`, `Category`, `QuizForm`, `QuestionForm`, `AnswerOptionForm`, `QuizEdit`, `QuizSaved`, `TakeResponse`, `TakeQuestion`, `SubmitResult`, `QuizResult`, `MyAttempts`, `Statistics`, `LiveSessionInfo` и сообщения Live.
  - `class ApiError extends Error { status: number; body: ApiErrorBody }`; `fieldError(err, field): ApiErrorBody['fieldErrors'][0] | undefined`.
  - `tokens.ts`: `getAccess()`, `setTokens(access, refresh)`, `clearTokens()`, `getRefresh()` (refresh в `localStorage['quiz.refresh']`, access только в памяти); `onLogout(cb)` — подписка на принудительный выход.
  - `client.ts`: `api<T>(path: string, init?: RequestInit & { json?: unknown }): Promise<T>` — префикс `/api/v1`, заголовок `Authorization`, `json` → тело + `Content-Type`; 204 → `undefined`; не-2xx → `ApiError`. При 401 на защищённом пути: один общий `refresh()` (single-flight промис), повтор запроса один раз; если `refresh` не удался — `clearTokens()` и событие выхода. `refresh(): Promise<boolean>`.
  - `AuthProvider` + `useAuth(): { user: Me | null, ready: boolean, login(email, password), register(form), logout(), updateLanguage(lang) }`. При старте: есть refresh → `refresh()` → `GET /me`; `ready` после попытки. `login/register` передают текущий язык (`useI18n().lang`); после входа язык интерфейса = `user.language` (если задан). `logout` → `POST /auth/logout`, `clearTokens()`.

- [ ] **Step 1: Failing tests** (`client.test.ts`, MSW):
  - `addsBearerHeader`: после `setTokens('A','R')` обработчик `/api/v1/me` видит `Authorization: Bearer A`.
  - `refreshesOnceForParallel401`: `/api/v1/me` и `/api/v1/quizzes` отвечают 401 на токен `A` и 200 на `B`; `/auth/refresh` → `{accessToken:'B', refreshToken:'R2', ...}`; `Promise.all` двух `api()` → оба OK; счётчик вызовов `/auth/refresh` === 1; `getRefresh() === 'R2'`.
  - `failedRefreshLogsOut`: `/auth/refresh` → 401 → `api()` отклоняется `ApiError` 401, `getRefresh() === null`, вызван колбэк `onLogout`.
  - `apiErrorCarriesBody`: 400 с `{code:'validation.form.fixFields', fieldErrors:[{field:'title',...}]}` → `ApiError.body.fieldErrors[0].field === 'title'`.
  `AuthProvider.test.tsx`: `loginSetsUserAndLanguage` (ответ `user.language:'kk'` → `useI18n().lang === 'kk'`); `startupRestoresSessionFromRefresh`; `logoutClearsUser`.
- [ ] **Step 2:** Run — FAIL. **Step 3:** Реализовать. **Step 4:** Run + build — PASS.
- [ ] **Step 5: Commit** — `feat(frontend): API client with JWT refresh and auth context`

### Task 4: Оболочка, маршруты, навигация

**Files:**
- Create: `frontend/src/app/router.tsx`, `frontend/src/layout/Navbar.tsx`, `frontend/src/layout/LangSwitch.tsx`, `frontend/src/layout/Layout.tsx`, `frontend/src/routes/guards.tsx`, `frontend/src/pages/ErrorPage.tsx`
- Modify: `frontend/src/App.tsx` — `QueryClientProvider` → `I18nProvider` → `AuthProvider` → `RouterProvider`
- Test: `frontend/src/layout/Navbar.test.tsx`, `frontend/src/routes/guards.test.tsx`

**Interfaces:**
- Consumes: `useAuth`, `useI18n` (Tasks 2–3).
- Produces:
  - `<RequireAuth/>` (не вошёл → `/login`, пока `!ready` — ничего не рисует), `<RequireRole role="TEACHER"|"STUDENT"/>` (чужая роль → `ErrorPage status={403}`), `<GuestOnly/>` (вошёл → `/dashboard`).
  - `ErrorPage({status: 403 | 404 | 500})` — тексты `error.<status>.title/text`, `error.generic.*`, кнопка `error.goBack`.
  - Navbar как `fragments/layout.html :: navbar`: вкладки Dashboard, My Attempts (STUDENT), Statistics (TEACHER), активная по маршруту; имя, `t('enum.role.'+role)`, Log out; `LangSwitch` RU | KZ | EN — `setLang`, а у вошедшего ещё `updateLanguage` (`PATCH /me`).
  - Заглушки страниц (`<h1>` с заголовком) для всех маршрутов — заменяются в Task 5–10.

- [ ] **Step 1: Failing tests:** студент видит вкладку `nav.attempts` и не видит `nav.statistics` (учитель — наоборот); `LangSwitch` → клик KZ меняет `document.documentElement.lang` на `kk` и вызывает `PATCH /api/v1/me` с `{language:'kk'}`; аноним на `/statistics` попадает на `/login`; студент на `/statistics` видит текст `error.403.title`; неизвестный путь → `error.404.title`.
- [ ] **Step 2:** Run — FAIL. **Step 3:** Реализовать. **Step 4:** Run + build — PASS.
- [ ] **Step 5: Commit** — `feat(frontend): layout, navbar, language switch and route guards`

### Task 5: Вход и регистрация

**Files:**
- Create: `frontend/src/pages/AuthPage.tsx` (по `templates/auth.html`: интро-панель слева, карточка с табами Login | Register, переключатель роли Teacher/Student), `frontend/src/components/FieldError.tsx`
- Test: `frontend/src/pages/AuthPage.test.tsx`

**Interfaces:**
- Produces: `FieldError({error?: {code, args}})` — `<div class="field-error">t(code, ...args)</div>` или ничего; переиспользуется всеми формами.
- Маршруты `/login` и `/register` открывают нужный таб; успешный вход/регистрация → `/dashboard`.

- [ ] **Step 1: Failing tests:** вход с неверным паролем (MSW 401 `auth.login.error`) показывает перевод `auth.login.error`; регистрация с занятым email (400, `fieldErrors[email]=validation.email.taken`) показывает ошибку под полем email; успешная регистрация отправляет `role:'TEACHER'` после клика по кнопке роли Teacher и ведёт на `/dashboard`.
- [ ] **Step 2:** FAIL. **Step 3:** Реализовать. **Step 4:** PASS + build.
- [ ] **Step 5: Commit** — `feat(frontend): login and registration`

### Task 6: Dashboard

**Files:**
- Create: `frontend/src/pages/DashboardPage.tsx` (по `templates/dashboard.html`), `frontend/src/components/CodeInput.tsx` (по `static/js/join-code.js`), `frontend/src/components/QuizCard.tsx`, `frontend/src/utils/duration.ts`
- Test: `frontend/src/components/CodeInput.test.tsx`, `frontend/src/pages/DashboardPage.test.tsx`, `frontend/src/utils/duration.test.ts`

**Interfaces:**
- Produces:
  - `CodeInput({length: 6, value, onChange(code: string), label})` — 6 ячеек, только цифры, автопереход фокуса, Backspace назад, вставка: из буфера берутся только цифры, первые 6.
  - `clock(seconds: number): string` — как `Durations.clock`: `75 → '1:15'`, `3725 → '1:02:05'`.
  - Dashboard: блок «Join with a code» (`POST /quizzes/join` → `/quizzes/:id/take?code=…`; ошибка → текст по коду), Live PIN (`POST /live/join` → `/live/:id/play`) — для студента; фильтр категорий (чипы, название `t('category.'+code)` или `name`); сетка карточек (`GET /quizzes?categoryId=`); у учителя — «Create quiz», «My quizzes» со статусом, Edit, Statistics (`/statistics?quizId=`), Start live (`POST /live?quizId=` → `/live/:id/host`).

- [ ] **Step 1: Failing tests:** `CodeInput` — вставка `"12 34 56789"` даёт `onChange('123456')`, буквы игнорируются, после ввода цифры фокус переходит в следующую ячейку; `clock` — примеры выше; Dashboard — студент видит карточки из MSW и не видит «Create quiz»; неверный код показывает перевод кода ошибки; учитель видит «My quizzes» со статусом `enum.quizStatus.DRAFT`.
- [ ] **Step 2:** FAIL. **Step 3:** Реализовать. **Step 4:** PASS + build.
- [ ] **Step 5: Commit** — `feat(frontend): dashboard with join code, catalog and teacher quizzes`

### Task 7: Конструктор квиза

**Files:**
- Create: `frontend/src/pages/QuizBuilderPage.tsx` (по `templates/quiz-form.html` и `static/js/quiz-builder.js`), `frontend/src/builder/quizFormState.ts`, `frontend/src/builder/QuestionEditor.tsx`, `frontend/src/api/saveQuiz.ts`
- Test: `frontend/src/builder/quizFormState.test.ts`, `frontend/src/pages/QuizBuilderPage.test.tsx`

**Interfaces:**
- Produces:
  - `quizFormState.ts` — чистые функции над `QuizForm`: `addQuestion(form)`, `removeQuestion(form, i)`, `changeType(form, i, type)` (TRUE_FALSE → ровно 2 варианта «True»/«False», показываются как `t('common.answer.true/false')`), `addOption(form, i)` / `removeOption(form, i, j)` в пределах 2–6, `setCorrect(form, i, j)` (single/true-false: `correctIndex`; multiple: флаг `correct`).
  - `saveQuiz(form: QuizForm, images: Map<number, File>, opts: {id?: number, publish: boolean}): Promise<QuizSaved>` — `multipart/form-data`: часть `quiz` = `new Blob([JSON.stringify(form)], {type:'application/json'})`, файлы `image-<i>`; `POST /quizzes` или `PUT /quizzes/:id`, `?publish=`.
  - Страница: детали (Title, Description, Category, Public), список вопросов (тип, текст, картинка с превью / удалением → `removeImage`, варианты A–F, правильный, таймер 10–300), Add question, Save, Publish; после сохранения — переход на `/quizzes/:id/edit`, показ join code и сообщения `quiz.builder.saved` / `quiz.builder.published`. Ошибки: `fieldErrors[].field` вида `questions[2].options[1].text` → под этим полем; общие — сверху (`validation.form.fixFields`). Индексы картинок пересчитываются при удалении вопроса.

- [ ] **Step 1: Failing tests:** `quizFormState` — `removeQuestion` сдвигает следующие вопросы, `changeType(..., 'TRUE_FALSE')` даёт 2 варианта, `addOption` не превышает 6, `removeOption` не опускается ниже 2; страница — ответ 400 с `questions[1].options[0].text` показывает ошибку именно под первым вариантом второго вопроса и введённый заголовок остаётся; Publish отправляет `publish=true` и multipart с частью `quiz` (проверить в MSW-обработчике `formData.get('quiz')`); картинка второго вопроса уходит как `image-1`.
- [ ] **Step 2:** FAIL. **Step 3:** Реализовать. **Step 4:** PASS + build.
- [ ] **Step 5: Commit** — `feat(frontend): quiz builder`

### Task 8: Прохождение и результат

**Files:**
- Create: `frontend/src/pages/QuizTakePage.tsx` (по `quiz-take.html`, `timer.js`, `quiz-taking.js`), `frontend/src/pages/QuizResultPage.tsx` (по `quiz-result.html`), `frontend/src/hooks/useCountdown.ts`
- Test: `frontend/src/pages/QuizTakePage.test.tsx`, `frontend/src/pages/QuizResultPage.test.tsx`

**Interfaces:**
- Produces:
  - `useCountdown(seconds: number, onDone: () => void, key: unknown): number` — оставшиеся секунды; перезапуск при смене `key` (id вопроса); `onDone` ровно один раз.
  - Прохождение: `GET /quizzes/:id/take?code=` → вопрос или `finishedAttemptId` (→ `/attempts/:id`). «Question X of N», прогресс-бар, таймер (`remainingSeconds` от сервера), радио/чекбоксы, клавиши 1–6 и A–F, подсказка «Answer selected», Next выключена до выбора, на последнем — Finish. Таймер 0 → ответ с `optionIds: []`. Отправка блокирует кнопки до ответа сервера (без двойной отправки). Exit → `confirm(t('quiz.take.js.exitConfirm'))` → `POST /attempts/:id/exit` → `/dashboard`.
  - Результат: крупный процент, Correct / Incorrect / Time spent (`clock`), список вопросов с отметками, ответ студента и правильный (True/False переводятся), Retry quiz (`/quizzes/:quizId/take`), Back to Dashboard.

- [ ] **Step 1: Failing tests** (fake timers): Next выключена до выбора; клавиша `2` выбирает второй вариант; истечение таймера отправляет один запрос с `optionIds: []` (счётчик в MSW === 1, даже если сразу нажать Next); ответ `finished:true` ведёт на `/attempts/:id`; повторный заход на страницу показывает вопрос, который вернул сервер (номер 3 из 5); результат показывает `75%` и `1:15` для `timeSpentSeconds: 75`.
- [ ] **Step 2:** FAIL. **Step 3:** Реализовать. **Step 4:** PASS + build.
- [ ] **Step 5: Commit** — `feat(frontend): quiz taking and result`

### Task 9: My Attempts и статистика

**Files:**
- Create: `frontend/src/pages/MyAttemptsPage.tsx` (по `my-attempts.html`), `frontend/src/pages/StatisticsPage.tsx` (по `statistics.html` + `statistics-chart.js`), `frontend/src/components/BarChart.tsx`
- Test: `frontend/src/pages/MyAttemptsPage.test.tsx`, `frontend/src/pages/StatisticsPage.test.tsx`

**Interfaces:**
- Produces:
  - My Attempts: сводка (всего, средний, лучший), поиск по названию и период (`enum.period.*`) в query-параметрах URL, таблица (квиз, категория, дата `Intl.DateTimeFormat(lang)`, балл, время, View → `/attempts/:id`, метка Live), пустое состояние с «Browse quizzes».
  - Статистика: фильтры квиз / период в URL (`?quizId=&period=`), три стат-блока, `BarChart({values: number[], labels: string[]})` с подписями `0–20 … 81–100`, «Hardest questions», «Leaderboard».

- [ ] **Step 1: Failing tests:** пустой список показывает `attempts.empty.title` и ссылку `attempts.browse` на Dashboard; смена периода меняет запрос (`period=WEEK` в MSW); статистика рисует 5 столбцов с подписями бакетов и строки лидерборда; выбор квиза кладёт `quizId` в URL.
- [ ] **Step 2:** FAIL. **Step 3:** Реализовать. **Step 4:** PASS + build.
- [ ] **Step 5: Commit** — `feat(frontend): my attempts and statistics`

### Task 10: Live

**Files:**
- Create: `frontend/src/live/useLiveSocket.ts`, `frontend/src/live/liveTypes.ts`, `frontend/src/live/hostReducer.ts`, `frontend/src/live/playerReducer.ts`, `frontend/src/pages/LiveHostPage.tsx` (по `live-host.html`, `live-common.js`, `live-host.js`), `frontend/src/pages/LivePlayerPage.tsx` (по `live-player.html`, `live-player.js`)
- Test: `frontend/src/live/hostReducer.test.ts`, `frontend/src/live/playerReducer.test.ts`

**Interfaces:**
- Consumes: `getAccess`, `refresh` (Task 3).
- Produces:
  - `useLiveSocket(sessionId, subscriptions: Record<string, (body: unknown) => void>)` → `{ status: 'connecting'|'connected'|'reconnecting', send(dest: string, body?: object) }`. `@stomp/stompjs` `Client` на `ws(s)://<host>/ws-api`, `connectHeaders: {Authorization: 'Bearer '+getAccess()}`; перед каждым переподключением (`beforeConnect`) — свежий токен (при необходимости `refresh()`); после подключения — подписки и `send('/app/live/:id/sync')`.
  - Адреса: топики `/topic/live/:id/{lobby,question,reveal,finished,progress}` (progress — только хост), личные `/user/queue/live/{state,answer-ack,result,final,error}`; команды `/app/live/:id/{join,start,next,reveal,finish,end,answer,sync}`.
  - `hostReducer(state, message)` / `playerReducer(state, message)` — чистые функции экранов: lobby → question → reveal → finished; `state` с сервера восстанавливает экран после перезагрузки (Review Focus 3).
  - Ошибки Live — `t(error.code)`; статус соединения — `live.js.connecting / connected / reconnecting`.

- [ ] **Step 1: Failing tests** для редьюсеров: lobby-сообщение обновляет список участников; `question` переключает экран и сбрасывает выбор игрока; `answer-ack RECEIVED` блокирует варианты; `reveal` показывает правильные варианты и лидерборд; сообщение `state` со статусом `QUESTION` и `answered:true` восстанавливает экран вопроса с заблокированными вариантами.
- [ ] **Step 2:** FAIL. **Step 3:** Реализовать хук и страницы. **Step 4:** PASS + build.
- [ ] **Step 5:** Ручная проверка с запущенным бэкендом: учитель (одно окно) и студент (второе окно, другой браузерный профиль или приватное окно) проходят Live-раунд до финала; перезагрузка страницы игрока посреди вопроса возвращает его в игру.
- [ ] **Step 6: Commit** — `feat(frontend): live host and player over STOMP`

### Task 11: Документация и сквозная проверка

**Files:**
- Modify: корневой `README.md` — раздел «Frontend»: `cd frontend`, `npm install`, `npm run dev` (бэкенд должен работать на 8080), `npm run test`, `npm run build`; `npm run i18n` после изменения `messages_*.properties`.
- Create: `frontend/README.md` — структура `src/`, где API-клиент, переводы, Live.

- [ ] **Step 1:** Run `npm run test` и `npm run build` — PASS; бэкенд `./mvnw -q test` — PASS (не трогали, но проверить).
- [ ] **Step 2:** Сквозная проверка в браузере (бэкенд + `npm run dev`) на демо-данных, в каждом из трёх языков хотя бы по одному экрану и полностью на русском: регистрация, вход, Dashboard, вход по коду, конструктор (с картинкой, черновик → публикация), прохождение с истечением таймера, результат, My Attempts, статистика, Live хост + игрок, выход; ширина 360px для Dashboard и прохождения.
- [ ] **Step 3: Commit** — `docs: how to run the React frontend`
