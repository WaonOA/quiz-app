/** Found questions → questions for the quiz editor. `ask` turns a definition into the text of a question. */
export function toEditorQuestions(items, ask) {
  return items.map((q) => ({
    id: null,
    type: q.type,
    text: q.fromCard ? ask(q.text) : q.text,
    explanation: q.explanation,
    timeLimitSeconds: q.timeLimitSeconds,
    correctIndex: q.correctIndex,
    options: q.options.map((o) => ({ id: null, text: o.text, matchText: '', correct: o.correct })),
    imageUrl: null,
  }))
}

export const needsAnswer = (q) => q.type === 'SINGLE_CHOICE' && q.correctIndex === null
