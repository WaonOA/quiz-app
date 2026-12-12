import { useEffect } from 'react'

/** The name of the page in the browser tab and history. */
export function usePageTitle(title) {
  useEffect(() => {
    document.title = title ? `${title} · !Quiz` : '!Quiz'
    return () => {
      document.title = '!Quiz'
    }
  }, [title])
}
