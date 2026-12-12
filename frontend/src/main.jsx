import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './styles/style.css'
import './styles/app.css'
import App from './App'

// Installing on a phone. Not in development: a cached shell would hide the latest changes.
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  // Without it the site still works, only not offline.
  navigator.serviceWorker.register('/sw.js').catch(() => {})
}

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
