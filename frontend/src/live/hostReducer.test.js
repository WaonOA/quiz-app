import { describe, expect, test } from 'vitest'
import { question, reveal, state } from '../test/liveFixtures'
import { hostReducer, initialHost } from './hostReducer'

describe('hostReducer', () => {
  test('a lobby message updates the players', () => {
    const s = hostReducer(initialHost, {
      type: 'lobby',
      lobby: {
        count: 2,
        participants: [
          { id: 1, nickname: 'A' },
          { id: 2, nickname: 'B' },
        ],
      },
    })
    expect(s.lobby.count).toBe(2)
    expect(s.screen).toBe('LOBBY')
  })

  test('a question opens the question screen with no answers yet', () => {
    const s = hostReducer(
      { ...initialHost, progress: { answered: 4, total: 4 } },
      { type: 'question', question: question() },
    )
    expect(s.screen).toBe('QUESTION')
    expect(s.question?.questionId).toBe(11)
    expect(s.progress.answered).toBe(0)
    expect(s.busy).toBe(false)
  })

  test('progress counts answers of the current question only', () => {
    let s = hostReducer(initialHost, { type: 'question', question: question() })
    s = hostReducer(s, { type: 'progress', progress: { questionId: 11, answered: 2, total: 3 } })
    expect(s.progress).toMatchObject({ answered: 2, total: 3 })
    s = hostReducer(s, { type: 'progress', progress: { questionId: 99, answered: 7, total: 7 } })
    expect(s.progress.answered).toBe(2)
  })

  test('reveal shows the answers and the leaderboard', () => {
    let s = hostReducer(initialHost, { type: 'question', question: question() })
    s = hostReducer(s, { type: 'reveal', reveal: reveal({ last: true }) })
    expect(s.screen).toBe('REVEAL')
    expect(s.reveal?.last).toBe(true)
    expect(s.question?.text).toBe('Capital of France?')
  })

  test('busy is set by a command and cleared by an error', () => {
    let s = hostReducer(initialHost, { type: 'busy' })
    expect(s.busy).toBe(true)
    s = hostReducer(s, { type: 'error' })
    expect(s.busy).toBe(false)
  })

  test('state after a reload restores the reveal screen with its question', () => {
    const s = hostReducer(initialHost, {
      type: 'state',
      state: state({ role: 'HOST', status: 'REVEAL', question: question(), reveal: reveal() }),
    })
    expect(s.screen).toBe('REVEAL')
    expect(s.question?.questionId).toBe(11)
    expect(s.lobby.count).toBe(1)
  })

  test('finished shows the final ranking', () => {
    const s = hostReducer(initialHost, { type: 'finished', finished: { leaderboard: reveal().leaderboard } })
    expect(s.screen).toBe('FINISHED')
    expect(s.finished?.leaderboard).toHaveLength(1)
  })
})

test('a self-paced game shows the progress, also after a reload, until it is finished', () => {
  const pace = { total: 3, finished: 0, entries: [] }
  let s = hostReducer(initialHost, { type: 'pace', pace })
  expect(s).toMatchObject({ screen: 'PACE', pace })
  s = hostReducer(initialHost, { type: 'state', state: state({ role: 'HOST', status: 'PACE', pace }) })
  expect(s).toMatchObject({ screen: 'PACE', pace })
  s = hostReducer(s, { type: 'finished', finished: { leaderboard: [] } })
  expect(hostReducer(s, { type: 'pace', pace }).screen).toBe('FINISHED')
})

test('the host keeps the list of players who left the page, also from a snapshot', () => {
  const entries = [{ participantId: 7, nickname: 'Dana', count: 2 }]
  expect(hostReducer(initialHost, { type: 'away', away: { entries } }).away).toEqual(entries)
  const restored = hostReducer(initialHost, { type: 'state', state: { status: 'PACE', away: { entries } } })
  expect(restored.away).toEqual(entries)
})
