import { useAuth } from '../auth/AuthProvider'
import { LANGS, type Lang } from '../i18n/i18n'
import { useI18n } from '../i18n/I18nProvider'

const LABELS: Record<Lang, { short: string; native: string }> = {
  ru: { short: 'RU', native: 'Русский' },
  kk: { short: 'KZ', native: 'Қазақша' },
  en: { short: 'EN', native: 'English' },
}

/** RU | KZ | EN. A signed-in user's choice is also saved on the account. */
export function LangSwitch() {
  const { lang, t } = useI18n()
  const { updateLanguage } = useAuth()
  return (
    <div className="lang-switch" role="group" aria-label={t('nav.language')}>
      {LANGS.map((code) => (
        <button
          key={code}
          type="button"
          className={`lang-option${code === lang ? ' active' : ''}`}
          title={LABELS[code].native}
          lang={code}
          aria-pressed={code === lang}
          onClick={() => void updateLanguage(code).catch(() => {})}
        >
          {LABELS[code].short}
        </button>
      ))}
    </div>
  )
}
