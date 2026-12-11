import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { expect, test, vi } from 'vitest'
import { CodeInput } from './CodeInput'

function Harness({ onChange }: { onChange: (code: string) => void }) {
  const [value, setValue] = useState('')
  return (
    <CodeInput
      value={value}
      onChange={(code) => {
        setValue(code)
        onChange(code)
      }}
      cellLabel={(i) => `Digit ${i}`}
    />
  )
}

const cells = () => screen.getAllByRole('textbox') as HTMLInputElement[]

test('typing a digit moves focus to the next cell; letters are ignored', async () => {
  const onChange = vi.fn()
  render(<Harness onChange={onChange} />)
  await userEvent.click(cells()[0])
  await userEvent.keyboard('a1')
  expect(cells()[0]).toHaveValue('1')
  expect(cells()[1]).toHaveFocus()
  expect(onChange).toHaveBeenLastCalledWith('1')
})

test('pasting keeps only digits and the first six', async () => {
  const onChange = vi.fn()
  render(<Harness onChange={onChange} />)
  fireEvent.paste(cells()[0], { clipboardData: { getData: () => '12 34 56789' } })
  expect(onChange).toHaveBeenLastCalledWith('123456')
  expect(cells().map((c) => c.value).join('')).toBe('123456')
})

test('backspace in an empty cell clears and focuses the previous one', async () => {
  const onChange = vi.fn()
  render(<Harness onChange={onChange} />)
  await userEvent.click(cells()[0])
  await userEvent.keyboard('12')
  expect(cells()[2]).toHaveFocus()
  await userEvent.keyboard('{Backspace}')
  expect(cells()[1]).toHaveFocus()
  expect(onChange).toHaveBeenLastCalledWith('1')
})

test('each cell has its own label', () => {
  render(<Harness onChange={() => {}} />)
  expect(screen.getByLabelText('Digit 6')).toBeInTheDocument()
})

test('digits typed faster than the parent re-renders are all kept', () => {
  const onChange = vi.fn()
  // The parent has not re-rendered yet: value stays '' while keys arrive.
  render(<CodeInput value="" onChange={onChange} cellLabel={(i) => `Digit ${i}`} />)
  fireEvent.change(screen.getByLabelText('Digit 1'), { target: { value: '8' } })
  fireEvent.change(screen.getByLabelText('Digit 2'), { target: { value: '3' } })
  fireEvent.change(screen.getByLabelText('Digit 3'), { target: { value: '1' } })
  expect(onChange).toHaveBeenLastCalledWith('831')
})
