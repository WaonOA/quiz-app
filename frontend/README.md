# !Quiz — React client

Vite + React + TypeScript client for the !Quiz backend. How to run it: see the root `README.md`.

## Layout of `src/`

```
app/         router.tsx — all routes; role guards wrap teacher-only and student-only pages
api/         client.ts — fetch wrapper: access token in memory, refresh token in localStorage,
             one shared refresh on 401, errors as ApiError {status, body: {code, args, fieldErrors}}
             saveQuiz.ts — multipart save of a quiz with its images; types.ts — DTOs of /api/v1
auth/        AuthProvider (current user, login, register, logout, language), tokens.ts
i18n/        ru.json, kk.json, en.json — the only copy of the texts; edit them here
             (dictionaries.test.ts checks keys, placeholders, plurals and that every used key exists),
             i18n.ts — t(key, ...args) with {0} placeholders and plural keys .one/.few/.many
layout/      Navbar, language switch, page layout
routes/      RequireAuth, RequireRole, GuestOnly
pages/       one file per screen (Auth, Dashboard, QuizBuilder, QuizTake, QuizResult, MyAttempts,
             Statistics, LiveHost, LivePlayer, ErrorPage) with its test next to it
builder/     quiz builder state (pure functions) and the question editor
live/        STOMP connection (useLiveSocket), server-synced countdown, host/player reducers,
             message types, shared Live widgets
components/  code cells, quiz card, form errors, bar chart, period filter
utils/       durations, dates, category names, answer texts
styles/      style.css (design system) and app.css
test/        Vitest setup, MSW server, renderApp() helper, fixtures
```

## Rules

- Errors from the API come as message codes; the text is always taken from the translations.
- Correct answers are never part of what the take screen receives; they come only with the result.
- Live: the server is the source of truth. On every (re)connect the client sends `join` (player) or
  `sync` (host) and rebuilds the screen from the returned state.
