import type { LiveState, QuestionMessage, RevealMessage } from '../live/liveTypes'

export const question = (over: Partial<QuestionMessage> = {}): QuestionMessage => ({
  questionId: 11, index: 0, total: 3, text: 'Capital of France?', type: 'SINGLE_CHOICE', imageUrl: null,
  options: [
    { id: 1, letter: 'A', text: 'Paris' },
    { id: 2, letter: 'B', text: 'Rome' },
  ],
  timeLimitSeconds: 20, serverStartTime: 1000, serverNow: 1000, ...over,
})

export const reveal = (over: Partial<RevealMessage> = {}): RevealMessage => ({
  questionId: 11, index: 0, total: 3, last: false, correctOptionIds: [1],
  distribution: [{ optionId: 1, count: 2 }, { optionId: 2, count: 1 }], answered: 3,
  leaderboard: [{ participantId: 5, place: 1, nickname: 'Dana', score: 950, change: 0 }], ...over,
})

export const state = (over: Partial<LiveState> = {}): LiveState => ({
  role: 'PLAYER', status: 'LOBBY', sessionId: 9, quizTitle: 'Geo', pin: '123456', totalQuestions: 3,
  currentIndex: -1, participant: true, lobby: { count: 1, participants: [{ id: 5, nickname: 'Dana' }] },
  question: null, eligible: true, answered: false, progress: null, reveal: null, personal: null,
  finished: null, personalFinal: null, ...over,
})
