import type {
  FinishedMessage, LiveState, LobbyMessage, ProgressMessage, QuestionMessage, RevealMessage,
} from './liveTypes'

export type HostScreen = 'LOBBY' | 'QUESTION' | 'REVEAL' | 'FINISHED'

export interface HostState {
  screen: HostScreen
  lobby: LobbyMessage
  question: QuestionMessage | null
  progress: { answered: number; total: number }
  reveal: RevealMessage | null
  finished: FinishedMessage | null
  /** A command was sent and its answer is pending: its button stays off. */
  busy: boolean
}

export type HostAction =
  | { type: 'lobby'; lobby: LobbyMessage }
  | { type: 'question'; question: QuestionMessage }
  | { type: 'progress'; progress: ProgressMessage }
  | { type: 'reveal'; reveal: RevealMessage }
  | { type: 'finished'; finished: FinishedMessage }
  | { type: 'state'; state: LiveState }
  | { type: 'busy' }
  | { type: 'error' }

export const initialHost: HostState = {
  screen: 'LOBBY',
  lobby: { count: 0, participants: [] },
  question: null,
  progress: { answered: 0, total: 0 },
  reveal: null,
  finished: null,
  busy: false,
}

export function hostReducer(s: HostState, action: HostAction): HostState {
  switch (action.type) {
    case 'lobby':
      return { ...s, lobby: action.lobby }
    case 'question':
      return {
        ...s, screen: 'QUESTION', question: action.question, reveal: null, busy: false,
        progress: { answered: 0, total: s.lobby.count },
      }
    case 'progress':
      return s.question && action.progress.questionId === s.question.questionId
        ? { ...s, progress: { answered: action.progress.answered, total: action.progress.total } }
        : s
    case 'reveal':
      return { ...s, screen: 'REVEAL', reveal: action.reveal, busy: false }
    case 'finished':
      return { ...s, screen: 'FINISHED', finished: action.finished, busy: false }
    case 'busy':
      return { ...s, busy: true }
    case 'error':
      return { ...s, busy: false }
    case 'state': {
      const st = action.state
      const base: HostState = {
        ...s, busy: false, lobby: st.lobby ?? s.lobby, question: st.question ?? s.question,
        reveal: st.reveal, finished: st.finished,
        progress: st.progress ? { answered: st.progress.answered, total: st.progress.total } : s.progress,
      }
      return { ...base, screen: st.status }
    }
  }
}
