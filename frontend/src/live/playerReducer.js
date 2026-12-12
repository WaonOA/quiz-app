/** Line under the answers: a message key, shown with a ✓ or as an error. */

export const initialPlayer = {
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
  /** Own pace: questions and solutions come to this player only, and the player opens the next one. */
  selfPaced: false,
  /** Used boosters; null = the game is played without them. */
  boosts: null,
}

const RECEIVED = { key: 'live.js.answerReceived', check: true }

function openQuestion(s, question, answered) {
  return {
    ...s,
    screen: 'QUESTION',
    question,
    selected: [],
    answered,
    timeUp: false,
    status: answered ? RECEIVED : null,
    reveal: null,
    personal: null,
  }
}

export function playerReducer(s, action) {
  switch (action.type) {
    case 'lobby':
      return { ...s, lobby: action.lobby }
    case 'question':
      return openQuestion(s, action.question, false)
    case 'ownQuestion':
      return { ...openQuestion(s, action.question, false), selfPaced: true }
    case 'boosts': {
      // Hidden options must not stay selected.
      const hidden = action.boosts.hiddenOptionIds
      return { ...s, boosts: action.boosts, selected: s.selected.filter((id) => !hidden.includes(id)) }
    }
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
      return s.answered
        ? { ...s, timeUp: true }
        : { ...s, timeUp: true, status: { key: 'live.js.timeUp', error: true } }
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
      const base = { ...s, lobby: st.lobby ?? s.lobby, selfPaced: !!st.selfPaced, boosts: st.boosts ?? null }
      if (st.status === 'DONE') return { ...base, screen: 'DONE', personalFinal: st.personalFinal }
      if (st.status === 'QUESTION' && st.question) {
        return st.eligible
          ? openQuestion(base, st.question, st.answered)
          : { ...base, screen: 'LATE', question: st.question }
      }
      if (st.status === 'REVEAL') {
        return {
          ...base,
          screen: 'REVEAL',
          question: st.question ?? s.question,
          reveal: st.reveal,
          personal: st.personal,
        }
      }
      if (st.status === 'FINISHED') {
        return {
          ...base,
          screen: 'FINISHED',
          finished: st.finished,
          personalFinal: st.personalFinal ?? s.personalFinal,
        }
      }
      return { ...base, screen: 'LOBBY' }
    }
  }
}
