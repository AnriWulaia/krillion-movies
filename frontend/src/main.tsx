import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@fontsource/bodoni-moda/latin-500.css'
import '@fontsource/bodoni-moda/latin-700.css'
import '@fontsource/bodoni-moda/latin-500-italic.css'
import '@fontsource-variable/instrument-sans'
import { App } from './App'
import { SettingsProvider } from './game/settings'
import './styles.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <SettingsProvider>
      <App />
    </SettingsProvider>
  </StrictMode>,
)
