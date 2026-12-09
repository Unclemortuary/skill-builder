import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App'
import { rememberAgentSwitch } from './features/profile'
import './shared/theme.css'

// Before anything can change the address, so that the switch survives signing in
rememberAgentSwitch()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
