import { describe, expect, test } from 'vitest'
import {
  addOption, addQuestion, changeType, emptyForm, removeOption, removeQuestion, setCorrect, type DraftForm,
} from './quizFormState'

const withQuestions = (n: number): DraftForm => {
  let form = emptyForm()
  for (let i = 0; i < n; i++) form = addQuestion(form)
  return { ...form, questions: form.questions.map((q, i) => ({ ...q, text: `Q${i + 1}` })) }
}

describe('quizFormState', () => {
  test('a new question is single choice with 4 empty answers, the first correct, 30 seconds', () => {
    const q = addQuestion(emptyForm()).questions[0]
    expect(q.type).toBe('SINGLE_CHOICE')
    expect(q.options).toHaveLength(4)
    expect(q.correctIndex).toBe(0)
    expect(q.timeLimitSeconds).toBe(30)
  })

  test('removeQuestion shifts the following questions', () => {
    const form = removeQuestion(withQuestions(3), 0)
    expect(form.questions.map((q) => q.text)).toEqual(['Q2', 'Q3'])
  })

  test('changing to true/false keeps exactly two fixed answers', () => {
    const form = changeType(withQuestions(1), 0, 'TRUE_FALSE')
    expect(form.questions[0].options.map((o) => o.text)).toEqual(['True', 'False'])
    expect(form.questions[0].correctIndex).toBe(0)
  })

  test('leaving true/false gives 4 empty answers again', () => {
    const form = changeType(changeType(withQuestions(1), 0, 'TRUE_FALSE'), 0, 'SINGLE_CHOICE')
    expect(form.questions[0].options.map((o) => o.text)).toEqual(['', '', '', ''])
  })

  test('single → multiple marks the chosen answer as correct', () => {
    let form = setCorrect(withQuestions(1), 0, 2)
    form = changeType(form, 0, 'MULTIPLE_CHOICE')
    expect(form.questions[0].options.map((o) => o.correct)).toEqual([false, false, true, false])
  })

  test('multiple choice toggles answers independently', () => {
    let form = changeType(withQuestions(1), 0, 'MULTIPLE_CHOICE')
    // the first answer stays correct from single choice
    form = setCorrect(setCorrect(form, 0, 1), 0, 3)
    expect(form.questions[0].options.map((o) => o.correct)).toEqual([true, true, false, true])
    form = setCorrect(form, 0, 1)
    expect(form.questions[0].options.map((o) => o.correct)).toEqual([true, false, false, true])
  })

  test('answers stay between 2 and 6', () => {
    let form = withQuestions(1)
    for (let i = 0; i < 5; i++) form = addOption(form, 0)
    expect(form.questions[0].options).toHaveLength(6)
    for (let i = 0; i < 6; i++) form = removeOption(form, 0, 0)
    expect(form.questions[0].options).toHaveLength(2)
  })

  test('removing the correct single-choice answer makes the first one correct', () => {
    let form = setCorrect(withQuestions(1), 0, 2)
    form = removeOption(form, 0, 2)
    expect(form.questions[0].correctIndex).toBe(0)
    form = setCorrect(form, 0, 2)
    form = removeOption(form, 0, 0)
    expect(form.questions[0].correctIndex).toBe(1)
  })
})
