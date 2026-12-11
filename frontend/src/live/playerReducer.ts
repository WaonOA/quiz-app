import type {
  AnswerAck, FinishedMessage, LiveState, LobbyMessage, PersonalFinal, PersonalResult, QuestionMessage, RevealMessage,
} from './liveTypes'

export type PlayerScreen = 'LOBBY' | 'LATE' | 'QUESTION' | 'REVEAL' | 'FINISHED'

/** Line under the answers: a message key, shown with a ✓ or as an error. */
export interface PlayerStatus {
  key: string
  check?: boolean
  error?: boolean
}

export interface PlayerState {
  screen: PlayerScreen
  lobby: LobbyMessage
  question: QuestionMessage | null
  selected: number[]
  /** Answer sent (or received earlier): the answers are locked. */
  answered: boolean
  timeUp: boolean
  status: PlayerStatus | null
  reveal: RevealMessage | null
  personal: PersonalResult | null
  finished: FinishedMessage | null
  personalFinal: PersonalFinal | null
}

export type PlayerAction =
  | { type: 'lobby'; lobby: LobbyMessage }
  | { type: 'question'; question: QuestionMessage }
  | { type: 'choose'; optionId: number }
  | { type: 'sent' }
  | { type: 'ack'; ack: AnswerAck }
  | { type: 'timeUp' }
  | { type: 'error'; code: string }
  | { type: 'reveal'; reveal: RevealMessage }
  | { type: 'personal'; personal: PersonalResult }
  | { type: 'finished'; finished: FinishedMessage }
  | { type: 'final'; final: PersonalFinal }
  | { type: 'state'; state: LiveState }

export const initialPlayer: PlayerState = {
  screen: 'LOBBY',
  lobby: { count: 0, participants: [] },
  question: null,
  selected: [],
  answered: false,
  timeUp: false,
  status: null,
  reveal: null,
  personal: null,
  finished: null,
  personalFinal: null,
}

const RECEIVED: PlayerStatus = { key: 'live.js.answerReceived', check: true }

function openQuestion(s: PlayerState, question: QuestionMessage, answered: boolean): PlayerState {
  return {
    ...s, screen: 'QUESTION', question, selected: [], answered, timeUp: false,
    status: answered ? RECEIVED : null, reveal: null, personal: null,
  }
}

export function playerReducer(s: PlayerState, action: PlayerAction): PlayerState {
  switch (action.type) {
    case 'lobby':
      return { ...s, lobby: action.lobby }
    case 'question':
      return openQuestion(s, action.question, false)
    case 'choose': {
      if (s.answered || s.timeUp || !s.question) return s
      if (s.question.type !== 'MULTIPLE_CHOICE') return { ...s, selected: [action.optionId] }
      const selected = s.selected.includes(action.optionId)
        ? s.selected.filter((id) => id !== action.optionId)
        : [...s.selected, action.optionId]
      return { ...s, selected }
    }
    case 'sent':
      return { ...s, answered: true, status: { key: 'live.js.sending' } }
    case 'ack':
      return s.question && action.ack.questionId === s.question.questionId ? { ...s, status: RECEIVED } : s
    case 'timeUp':
      return s.answered ? { ...s, timeUp: true } : { ...s, timeUp: true, status: { key: 'live.js.timeUp', error: true } }
    case 'error':
      // The answer was not accepted: allow another try unless the time is over.
      if (!s.question || !s.answered || action.code === 'live.error.alreadyAnswered') return s
      return { ...s, answered: false, status: s.timeUp ? { key: action.code, error: true } : null }
    case 'reveal':
      return { ...s, screen: 'REVEAL', reveal: action.reveal, personal: null }
    case 'personal':
      return { ...s, screen: 'REVEAL', personal: action.personal }
    case 'finished':
      return { ...s, screen: 'FINISHED', finished: action.finished }
    case 'final':
      return { ...s, screen: 'FINISHED', personalFinal: action.final }
    case 'state': {
      const st = action.state
      const base = { ...s, lobby: st.lobby ?? s.lobby }
      if (st.status === 'QUESTION' && st.question) {
        return st.eligible ? openQuestion(base, st.question, st.answered) : { ...base, screen: 'LATE', question: st.question }
      }
      if (st.status === 'REVEAL') {
        return { ...base, screen: 'REVEAL', question: st.question ?? s.question, reveal: st.reveal, personal: st.personal }
      }
      if (st.status === 'FINISHED') {
        return { ...base, screen: 'FINISHED', finished: st.finished, personalFinal: st.personalFinal ?? s.personalFinal }
      }
      return { ...base, screen: 'LOBBY' }
    }
  }
}
