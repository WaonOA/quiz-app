// Messages of the Live game over STOMP (/ws-api). Mirrors kz.iitu.quiz.dto.live.*.
import type { QuestionType } from '../api/types'

export interface Participant {
  id: number
  nickname: string
}

export interface LobbyMessage {
  count: number
  participants: Participant[]
}

export interface LiveOption {
  id: number
  letter: string
  text: string
}

export interface QuestionMessage {
  questionId: number
  index: number
  total: number
  text: string
  type: QuestionType
  imageUrl: string | null
  options: LiveOption[]
  timeLimitSeconds: number
  serverStartTime: number
  serverNow: number
}

export interface ProgressMessage {
  questionId: number
  answered: number
  total: number
}

export interface LeaderboardEntry {
  participantId: number
  place: number
  nickname: string
  score: number
  change: number
}

export interface RevealMessage {
  questionId: number
  index: number
  total: number
  last: boolean
  correctOptionIds: number[]
  distribution: { optionId: number; count: number }[]
  answered: number
  leaderboard: LeaderboardEntry[]
}

export interface FinishedMessage {
  leaderboard: LeaderboardEntry[]
}

export interface PersonalResult {
  questionId: number
  eligible: boolean
  answered: boolean
  correct: boolean
  points: number
  score: number
  place: number
  participants: number
}

export interface PersonalFinal {
  place: number
  score: number
  participants: number
}

export interface AnswerAck {
  questionId: number
  status: string
}

export interface LiveError {
  code: string
}

export type LiveStatus = 'LOBBY' | 'QUESTION' | 'REVEAL' | 'FINISHED'

/** Full state sent on join / sync, so a reloaded page returns to where the game is. */
export interface LiveState {
  role: 'HOST' | 'PLAYER' | string
  status: LiveStatus
  sessionId: number
  quizTitle: string
  pin: string
  totalQuestions: number
  currentIndex: number
  participant: boolean
  lobby: LobbyMessage | null
  question: QuestionMessage | null
  eligible: boolean
  answered: boolean
  progress: ProgressMessage | null
  reveal: RevealMessage | null
  personal: PersonalResult | null
  finished: FinishedMessage | null
  personalFinal: PersonalFinal | null
}
