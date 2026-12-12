import { LangSwitch } from './LangSwitch'
import { ThemeSwitch } from './ThemeSwitch'

export function TopControls() {
  return (
    <div className="top-controls">
      <ThemeSwitch />
      <LangSwitch />
    </div>
  )
}
