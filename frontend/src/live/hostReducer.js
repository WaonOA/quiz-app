export const initialHost = {
  screen: 'LOBBY',
  lobby: { count: 0, participants: [] },
  question: null,
  progress: { answered: 0, total: 0 },
  reveal: null,
  finished: null,
  pace: null,
  away: [],
  busy: false,
}

export function hostReducer(s, action) {
  switch (action.type) {
    case 'lobby':
      return { ...s, lobby: action.lobby }
    case 'question':
      return {
        ...s,
        screen: 'QUESTION',
        question: action.question,
        reveal: null,
        busy: false,
        progress: { answered: 0, total: s.lobby.count },
      }
    case 'progress':
      return s.question && action.progress.questionId === s.question.questionId
        ? { ...s, progress: { answered: action.progress.answered, total: action.progress.total } }
        : s
    case 'reveal':
      return { ...s, screen: 'REVEAL', reveal: action.reveal, busy: false }
    case 'pace':
      return s.screen === 'FINISHED' ? s : { ...s, screen: 'PACE', pace: action.pace, busy: false }
    case 'finished':
      return { ...s, screen: 'FINISHED', finished: action.finished, busy: false }
    case 'away':
      return { ...s, away: action.away.entries }
    case 'busy':
      return { ...s, busy: true }
    case 'error':
      return { ...s, busy: false }
    case 'state': {
      const st = action.state
      const base = {
        ...s,
        busy: false,
        lobby: st.lobby ?? s.lobby,
        question: st.question ?? s.question,
        reveal: st.reveal,
        finished: st.finished,
        pace: st.pace ?? s.pace,
        away: st.away?.entries ?? s.away,
        progress: st.progress ? { answered: st.progress.answered, total: st.progress.total } : s.progress,
      }
      return { ...base, screen: st.status }
    }
  }
}
