/**
 * Google Classroom's share page with a link to the quiz: the teacher picks the class and the kind of post there.
 * The join code lets students open a private quiz.
 */
export function classroomLink(quizId, joinCode, title, origin = window.location.origin) {
  const url = `${origin}/quizzes/${quizId}/take?code=${joinCode}`
  return `https://classroom.google.com/share?${new URLSearchParams({ url, title })}`
}
