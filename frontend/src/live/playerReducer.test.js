import { describe, expect, test } from 'vitest'
import { question, reveal, state } from '../test/liveFixtures'
import { initialPlayer, playerReducer } from './playerReducer'

describe('playerReducer', () => {
  test('a new question resets the choice and unlocks the answers', () => {
    const before = { ...initialPlayer, selected: [2], answered: true, timeUp: true }
    const s = playerReducer(before, { type: 'question', question: question() })
    expect(s.screen).toBe('QUESTION')
    expect(s.selected).toEqual([])
    expect(s.answered).toBe(false)
    expect(s.timeUp).toBe(false)
  })

  test('multiple choice toggles, single choice replaces', () => {
    let s = playerReducer(initialPlayer, { type: 'question', question: question({ type: 'MULTIPLE_CHOICE' }) })
    s = playerReducer(s, { type: 'choose', optionId: 1 })
    s = playerReducer(s, { type: 'choose', optionId: 2 })
    expect(s.selected).toEqual([1, 2])
    s = playerReducer(s, { type: 'choose', optionId: 1 })
    expect(s.selected).toEqual([2])
    s = playerReducer(initialPlayer, { type: 'question', question: question() })
    s = playerReducer(playerReducer(s, { type: 'choose', optionId: 1 }), { type: 'choose', optionId: 2 })
    expect(s.selected).toEqual([2])
  })

  test('sending locks the answers; the ack confirms them', () => {
    let s = playerReducer(initialPlayer, { type: 'question', question: question() })
    s = playerReducer(s, { type: 'sent' })
    expect(s.answered).toBe(true)
    expect(s.status).toEqual({ key: 'live.js.sending' })
    s = playerReducer(s, { type: 'ack', ack: { questionId: 11, status: 'RECEIVED' } })
    expect(s.status).toEqual({ key: 'live.js.answerReceived', check: true })
  })

  test('choices are ignored once answered or after the time is up', () => {
    let s = playerReducer(initialPlayer, { type: 'question', question: question() })
    s = playerReducer(s, { type: 'timeUp' })
    expect(s.status).toEqual({ key: 'live.js.timeUp', error: true })
    expect(playerReducer(s, { type: 'choose', optionId: 1 }).selected).toEqual([])
  })

  test('a rejected answer can be sent again while time is left', () => {
    let s = playerReducer(initialPlayer, { type: 'question', question: question() })
    s = playerReducer(s, { type: 'sent' })
    s = playerReducer(s, { type: 'error', code: 'live.error.generic' })
    expect(s.answered).toBe(false)
    expect(s.status).toBeNull()
  })

  test('reveal then the personal result', () => {
    let s = playerReducer(initialPlayer, { type: 'question', question: question() })
    s = playerReducer(s, { type: 'reveal', reveal: reveal() })
    expect(s.screen).toBe('REVEAL')
    expect(s.personal).toBeNull()
    s = playerReducer(s, {
      type: 'personal',
      personal: {
        questionId: 11,
        eligible: true,
        answered: true,
        correct: true,
        points: 950,
        score: 950,
        place: 1,
        participants: 3,
      },
    })
    expect(s.personal?.points).toBe(950)
  })

  test('state after a reload restores an answered question with locked answers', () => {
    const s = playerReducer(initialPlayer, {
      type: 'state',
      state: state({ status: 'QUESTION', question: question(), answered: true }),
    })
    expect(s.screen).toBe('QUESTION')
    expect(s.answered).toBe(true)
    expect(s.status).toEqual({ key: 'live.js.answerReceived', check: true })
  })

  test('a player who joined during a question waits for the next one', () => {
    const s = playerReducer(initialPlayer, {
      type: 'state',
      state: state({ status: 'QUESTION', question: question(), eligible: false }),
    })
    expect(s.screen).toBe('LATE')
  })

  test('the final message shows the place', () => {
    const s = playerReducer(initialPlayer, { type: 'final', final: { place: 2, score: 1200, participants: 5 } })
    expect(s.screen).toBe('FINISHED')
    expect(s.personalFinal?.place).toBe(2)
  })
})

test('at own pace the player gets questions personally and keeps the mode after a reload', () => {
  let s = playerReducer(initialPlayer, { type: 'ownQuestion', question: question() })
  expect(s).toMatchObject({ screen: 'QUESTION', selfPaced: true, answered: false })
  s = playerReducer(initialPlayer, {
    type: 'state',
    state: state({ status: 'QUESTION', question: question(), selfPaced: true }),
  })
  expect(s).toMatchObject({ screen: 'QUESTION', selfPaced: true })
  s = playerReducer(s, {
    type: 'state',
    state: state({ status: 'DONE', selfPaced: true, personalFinal: { place: 1, score: 900, participants: 2 } }),
  })
  expect(s).toMatchObject({ screen: 'DONE', personalFinal: { score: 900 } })
})

test('options hidden by 50/50 are dropped from the selection', () => {
  let s = playerReducer(initialPlayer, { type: 'question', question: question({ type: 'MULTIPLE_CHOICE' }) })
  s = playerReducer(s, { type: 'choose', optionId: 1 })
  s = playerReducer(s, { type: 'choose', optionId: 2 })
  s = playerReducer(s, { type: 'boosts', boosts: { fiftyUsed: true, questionId: 11, hiddenOptionIds: [2] } })
  expect(s.selected).toEqual([1])
})
