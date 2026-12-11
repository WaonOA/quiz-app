# Промпт: веб-приложение «!Quiz» (Java Spring Boot)

> Скопируй всё ниже в Claude Code (или другой AI-агент), открытый в папке проекта, созданного в IntelliJ IDEA.

---

## Роль и задача

Ты — опытный Java / Spring Boot разработчик. Реализуй полноценное веб-приложение **!Quiz** — платформу для учебных заведений, где **преподаватели (Teacher)** создают и публикуют квизы, а **студенты (Student)** их проходят и отслеживают прогресс.

Проект уже создан через Spring Initializr в IntelliJ IDEA (Maven, Java 17, Spring Boot 3). Работай в существующей структуре, не меняй groupId/artifactId. Делай работу по этапам (см. «Порядок работы»), после каждого этапа проект должен собираться (`mvn clean package`) и запускаться.

## Технологический стек (строго)

- Java 17, Spring Boot 3, Maven
- Spring Web (MVC), Thymeleaf + `thymeleaf-extras-springsecurity6`
- Spring Data JPA / Hibernate, PostgreSQL
- Spring Security (BCrypt, form login, роли `TEACHER`, `STUDENT`)
- Spring Validation (Jakarta Bean Validation)
- Lombok, Spring Boot DevTools
- Тесты: JUnit 5, Mockito, Spring Security Test
- Фронтенд: только серверный рендеринг Thymeleaf + HTML + CSS + ванильный JavaScript (без React/Vue). Графики — чистый CSS/JS или Chart.js через CDN.

## Архитектура

Слоистая архитектура: **Browser (Thymeleaf) → Controller → Service → Repository → PostgreSQL**.

Пакеты (внутри базового пакета проекта):

```
config/       SecurityConfig, DataInitializer (демо-данные)
controller/   AuthController, DashboardController, QuizController, AttemptController, StatisticsController
service/      UserService, QuizService, AttemptService, StatisticsService, JoinCodeGenerator
repository/   UserRepository, CategoryRepository, QuizRepository, QuestionRepository,
              AnswerOptionRepository, AttemptRepository, AttemptAnswerRepository
entity/       User, Role(enum), Category, Quiz, QuizStatus(enum), Question, AnswerOption, Attempt, AttemptAnswer
dto/          RegisterForm, QuizForm, QuestionForm, AnswerOptionForm, QuizResultDto, StatisticsDto, ...
exception/    NotFoundException, AccessDeniedException, GlobalExceptionHandler (@ControllerAdvice)
```

Правила: контроллеры тонкие (только маппинг запросов и модель для шаблона), вся бизнес-логика и проверки прав — в сервисах. Сущности не передавать в формы напрямую — использовать DTO.

## Модель данных (PostgreSQL)

| Сущность | Поля |
|---|---|
| **User** | id, fullName, email (unique), passwordHash, role (TEACHER/STUDENT), createdAt |
| **Category** | id, name (unique) — напр. Math, Physics, History, Programming, Biology, English |
| **Quiz** | id, title, description, category (ManyToOne), author (User), status (DRAFT/PUBLISHED), isPublic (boolean), joinCode (6 цифр, unique), createdAt, updatedAt |
| **Question** | id, quiz (ManyToOne), text, timeLimitSeconds, orderIndex |
| **AnswerOption** | id, question (ManyToOne), text, correct (boolean), orderIndex (A–D) |
| **Attempt** | id, quiz, student (User), startedAt, finishedAt, scorePercent, correctCount, incorrectCount, timeSpentSeconds, completed (boolean) |
| **AttemptAnswer** | id, attempt, question, selectedOption (nullable — если время вышло), correct (boolean) |

Связи: Quiz 1→N Question (cascade ALL, orphanRemoval), Question 1→N AnswerOption (cascade ALL), Attempt 1→N AttemptAnswer. Использовать `FetchType.LAZY` и избегать N+1 (fetch join / `@EntityGraph` там, где нужно).

`application.properties`:
```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/quizdb
spring.datasource.username=postgres
spring.datasource.password=${DB_PASSWORD:postgres}
spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false
spring.thymeleaf.cache=false
```

## Бизнес-правила

1. **Регистрация:** fullName обязательно; email валидный и уникальный; пароль ≥ 8 символов; роль Teacher или Student. Пароль хранить только в виде BCrypt-хеша. После регистрации — автоматический вход и редирект на Dashboard.
2. **Доступ:** `/register`, `/login`, `/css/**`, `/js/**`, `/images/**` — открыты. `/quizzes/new`, `/quizzes/{id}/edit`, `/statistics/**` — только TEACHER. Прохождение квиза и `/attempts/**` — только STUDENT. Остальное — для любого аутентифицированного.
3. **Квиз:** у вопроса ровно 4 варианта ответа и ровно один правильный; лимит времени на вопрос (напр. 10–300 сек). Квиз можно сохранить как **Draft** (Save) или **Publish**. Публиковать можно только квиз с ≥ 1 вопросом и заполненными полями. Редактировать/публиковать квиз может только его автор.
4. **Код для входа:** при создании квиза генерируется уникальный 6-значный цифровой код (`JoinCodeGenerator`, проверка уникальности в БД). Студент вводит код на Dashboard → открывается этот квиз (только если он опубликован).
5. **Каталог:** на Dashboard показываются только PUBLISHED и public квизы; приватные доступны только по коду.
6. **Прохождение:** по одному вопросу за раз. Таймер на вопрос; когда время истекло — ответ засчитывается как пустой (неверный) и происходит автопереход. Правильные ответы **никогда** не отправляются в HTML до завершения квиза. Проверка ответов — только на сервере. Состояние попытки хранится в БД (Attempt + AttemptAnswer), чтобы обновление страницы не ломало прохождение.
7. **Результат:** scorePercent = correct / total × 100 (округлить до целого), correct/incorrect, затраченное время, разбор каждого вопроса (выбранный ответ и правильный).
8. **Лидерборд:** лучший результат каждого студента по квизу; при равенстве — меньшее время выше.
9. **Статистика (для автора квиза):** средний балл, число попыток, completion rate (завершённые / начатые попытки × 100%), распределение баллов (бакеты 0–20, 21–40, 41–60, 61–80, 81–100), самые сложные вопросы (наименьший % правильных), лидерборд. Фильтры: квиз и период (7 дней / 30 дней / всё время). Агрегаты считать JPQL/нативными запросами в репозиториях.

## Экраны (по дизайну Figma)

Общий **верхний navbar** на всех экранах после входа: логотип «!Quiz», вкладки **Dashboard**, **My Attempts** (Student), **Statistics** (Teacher), справа — имя пользователя, роль и кнопка **Log out**. Активная вкладка подсвечена зелёным. Показ элементов по роли — через `sec:authorize`.

1. **Register / Login** (`/register`, `/login`) — две колонки: слева панель-интро «Quiz workspace» (заголовок + короткое описание), справа карточка с табами **Login | Register**. Register: Full name, Email, Password, выбор роли Teacher/Student (две кнопки-переключателя), кнопка Register. Login: Email, Password, кнопка Login. Ошибки валидации — под полями.
2. **Dashboard** (`/dashboard`) — заголовок, блок **«Join with a code»** (6 отдельных ячеек для цифр, автопереход фокуса и вставка из буфера через JS, кнопка Join), фильтр по предмету (dropdown/чипы категорий), кнопка **Create quiz** (только Teacher). Сетка карточек квизов: тег категории, название, описание, количество вопросов, длительность (сумма таймеров), автор, кнопка Start (Student). У Teacher дополнительно — «My quizzes» со статусом Draft/Published и кнопками Edit / Statistics.
3. **Create quiz** (`/quizzes/new`, `/quizzes/{id}/edit`, Teacher) — блок деталей: Title, Description, Category (dropdown), переключатель **Public**. Ниже список вопросов: текст вопроса, 4 варианта (A–D) с радиокнопкой «correct», таймер (секунды), удаление вопроса. Кнопки **Add question** (добавляет блок через JS без перезагрузки; индексы полей `questions[i].options[j]` корректно пересчитываются), **Save** (draft), **Publish**. Показать join code после сохранения.
4. **Quiz taking** (`/quizzes/{id}/take`, Student) — название квиза, «Question X of N», прогресс-бар, обратный таймер, текст вопроса, 4 варианта A–D в виде радио-карточек (выбранная — с зелёной рамкой), подсказка «Answer selected», кнопки **Next** (на последнем вопросе — **Finish**) и **Exit quiz** (с подтверждением).
5. **Quiz result** (`/attempts/{id}`) — крупный итоговый процент, Correct / Incorrect / Time spent в блоках-статистиках, список вопросов с отметкой Correct (зелёный) / Incorrect (красный), ответ студента и правильный ответ. Кнопки **Retry quiz** и **Back to Dashboard**.
6. **My Attempts** (`/attempts`, Student) — сводка: всего попыток, средний балл, лучший балл. Таблица: квиз, категория, дата, балл, время, кнопка **View** (→ Quiz result). Поиск по названию и фильтр по дате. Пустое состояние с кнопкой **Browse quizzes** (→ Dashboard).
7. **Statistics** (`/statistics`, Teacher) — фильтры (квиз, период), три стат-блока (Average score, Attempts, Completion rate), столбчатая диаграмма распределения баллов, таблица «Hardest questions» (вопрос, % правильных), таблица **Leaderboard** (место, студент, лучший балл, время).

Навигация: Register/Login → Dashboard; Dashboard → Create quiz / Quiz taking / Statistics / My Attempts; Quiz taking → Quiz result → Retry или Dashboard; Log out → Login.

## Дизайн-система (CSS)

Вынести в CSS-переменные в `static/css/style.css`:

- **Primary:** тёмно-зелёный (напр. `#1F6F4A`, hover темнее) — кнопки, активные табы, выбранные варианты, метки «Correct», ключевые цифры.
- **Background:** белый для основной области, светло-серый (`#F5F6F7`) для панелей, стат-блоков и заголовков таблиц.
- **Text:** почти чёрный (`#111`) для заголовков, серый (`#6B7280`) для вторичного текста.
- **Borders:** тонкие светло-серые (`#E5E7EB`), скругление карточек ~8–12px.
- **Error:** красный для «Incorrect» и ошибок валидации.
- Один sans-serif шрифт (напр. Inter через Google Fonts, fallback system-ui).
- Компоненты: navbar, primary/secondary кнопки, inputs, select, toggle, quiz-card с тегом, radio-option (default / selected / correct / incorrect), progress bar, timer, stat-block, table, bar chart.
- Общие куски вынести в Thymeleaf-фрагменты (`templates/fragments/layout.html`: head, navbar).
- Адаптивность: нормально выглядит от 360px до 1440px.

> Если у тебя есть доступ к Figma MCP — сверяй экраны с файлом
> https://www.figma.com/design/hGZSwzcFdc9PbpSU5KqPJX/-Quiz и бери точные цвета, отступы и тексты оттуда.

## JavaScript (`static/js/`)

- `timer.js` — обратный отсчёт, при 0 автоматически отправляет форму текущего вопроса.
- `quiz-taking.js` — выбор варианта, подсказка «Answer selected», блокировка Next до выбора (кроме истечения таймера).
- `join-code.js` — 6 ячеек ввода, только цифры, автофокус, вставка 6 цифр.
- `quiz-builder.js` — Add/Remove question, пересчёт индексов полей.
- `statistics-chart.js` — столбчатая диаграмма распределения баллов.

## Демо-данные

`DataInitializer` (только если БД пустая): категории; teacher `teacher@quiz.kz` / `password123`; 2 студента `student1@quiz.kz`, `student2@quiz.kz` / `password123`; 3 опубликованных квиза по 5 вопросов; несколько попыток для наполнения статистики.

## Тесты

- Unit-тесты сервисов (Mockito): подсчёт баллов, генерация уникального кода, правила draft/publish, проверка автора, лидерборд (равенство по баллу → по времени).
- `@WebMvcTest` + Spring Security Test: STUDENT получает 403 на `/quizzes/new` и `/statistics`; аноним редиректится на `/login`.

## Порядок работы

1. `pom.xml` (проверь зависимости), `application.properties`, структура пакетов.
2. Entity + Repository + DataInitializer.
3. Security + регистрация/логин + layout/navbar + CSS дизайн-системы.
4. Dashboard + join by code.
5. Create quiz (builder, draft/publish).
6. Quiz taking + result.
7. My Attempts.
8. Statistics + leaderboard.
9. Тесты, обработка ошибок (свои страницы 403/404), README с инструкцией запуска.

После каждого этапа кратко сообщай, что сделано и как проверить в браузере (`http://localhost:8080`).
