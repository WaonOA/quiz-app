// Shapes of the backend's JSON (see Swagger at /swagger-ui.html). Dates are ISO strings.

export type Role = 'TEACHER' | 'STUDENT'
export type QuestionType = 'SINGLE_CHOICE' | 'MULTIPLE_CHOICE' | 'TRUE_FALSE'
export type QuizStatus = 'DRAFT' | 'PUBLISHED'
export type StatsPeriod = 'WEEK' | 'MONTH' | 'ALL'

export interface ApiFieldError {
  field: string
  code: string
  args: unknown[]
}

export interface ApiErrorBody {
  status: number
  code: string
  args: unknown[]
  fieldErrors: ApiFieldError[]
}

export interface Me {
  id: number
  fullName: string
  email: string
  role: Role
  language: string | null
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  expiresIn: number
  user: Me
}

export interface RegisterRequest {
  fullName: string
  email: string
  password: string
  role: Role
  language?: string
}

export interface Category {
  id: number
  code: string
  name: string
}

export interface QuizCard {
  id: number
  title: string
  description: string | null
  categoryCode: string | null
  categoryName: string | null
  authorName: string
  questionCount: number
  durationSeconds: number
  status: QuizStatus
  publicQuiz: boolean
  joinCode: string | null
}

export interface AnswerOptionForm {
  id?: number | null
  text: string
  correct: boolean
}

export interface QuestionForm {
  id?: number | null
  type: QuestionType
  text: string
  timeLimitSeconds: number
  correctIndex: number | null
  options: AnswerOptionForm[]
  imageUrl?: string | null
  removeImage: boolean
}

export interface QuizForm {
  title: string
  description: string
  categoryId: number | null
  publicQuiz: boolean
  questions: QuestionForm[]
}

export interface QuizEdit {
  quiz: QuizCard
  form: QuizForm
}

export interface QuizSaved {
  id: number
  joinCode: string | null
  status: QuizStatus
}

export interface OptionView {
  id: number
  letter: string
  text: string
}

export interface TakeQuestion {
  attemptId: number
  quizId: number
  quizTitle: string
  questionId: number
  number: number
  total: number
  type: QuestionType
  text: string
  imageUrl: string | null
  options: OptionView[]
  timeLimitSeconds: number
  remainingSeconds: number
}

export interface TakeResponse {
  question: TakeQuestion | null
  finishedAttemptId: number | null
}

export interface SubmitResult {
  attemptId: number
  quizId: number
  finished: boolean
}

export interface ResultItem {
  number: number
  type: QuestionType
  questionText: string
  imageUrl: string | null
  selectedAnswers: OptionView[]
  correctAnswers: OptionView[]
  correct: boolean
}

export interface QuizResult {
  attemptId: number
  quizId: number
  quizTitle: string
  categoryCode: string | null
  categoryName: string | null
  scorePercent: number
  correctCount: number
  incorrectCount: number
  timeSpentSeconds: number
  live: boolean
  items: ResultItem[]
}

export interface AttemptRow {
  attemptId: number
  quizTitle: string
  categoryCode: string | null
  categoryName: string | null
  finishedAt: string
  scorePercent: number
  timeSpentSeconds: number
  live: boolean
}

export interface MyAttempts {
  totalAttempts: number
  averageScore: number
  bestScore: number
  rows: AttemptRow[]
}

export interface Statistics {
  quizzes: { id: number; title: string }[]
  selectedQuizId: number | null
  period: StatsPeriod
  averageScore: number
  attempts: number
  completedAttempts: number
  completionRate: number
  distribution: number[]
  hardestQuestions: { questionId: number; text: string; type: QuestionType; answers: number; correctPercent: number }[]
  leaderboard: { place: number; studentId: number; studentName: string; bestScore: number; timeSpentSeconds: number }[]
}

export interface SessionRef {
  sessionId: number
}

export interface LiveSessionInfo {
  sessionId: number
  pin: string
  quizId: number
  quizTitle: string
  totalQuestions: number
  status: string
}
