const KEY = 'quiz.sound'

/** Short melodies built in the browser: [frequency in Hz, start in s, length in s]. */
const MELODIES = {
  start: [
    [392, 0, 0.12],
    [587, 0.12, 0.2],
  ],
  tick: [[880, 0, 0.05]],
  reveal: [[494, 0, 0.18]],
  correct: [
    [523, 0, 0.1],
    [659, 0.1, 0.1],
    [784, 0.2, 0.2],
  ],
  wrong: [
    [247, 0, 0.16],
    [185, 0.16, 0.26],
  ],
  finish: [
    [523, 0, 0.14],
    [659, 0.14, 0.14],
    [784, 0.28, 0.14],
    [1047, 0.42, 0.4],
  ],
}

let context = null

export const isSoundOn = () => localStorage.getItem(KEY) !== 'off'
export const setSoundOn = (on) => localStorage.setItem(KEY, on ? 'on' : 'off')

export function play(name) {
  if (!isSoundOn() || typeof AudioContext === 'undefined') return
  context ??= new AudioContext()
  // The browser keeps it suspended until the user has clicked something on the page.
  void context.resume()
  for (const [frequency, at, length] of MELODIES[name]) {
    const start = context.currentTime + at
    const tone = context.createOscillator()
    const volume = context.createGain()
    tone.type = 'triangle'
    tone.frequency.value = frequency
    volume.gain.setValueAtTime(0.12, start)
    volume.gain.exponentialRampToValueAtTime(0.001, start + length)
    tone.connect(volume).connect(context.destination)
    tone.start(start)
    tone.stop(start + length)
  }
}
