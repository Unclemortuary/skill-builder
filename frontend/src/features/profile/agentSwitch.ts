const KEY = 'llm'

/**
 * Opening the app with ?llm=off hides the assistant. It is remembered for the rest of the browser tab,
 * so that it survives signing in and moving between pages. Call it once, when the app starts.
 */
export function rememberAgentSwitch() {
  if (new URLSearchParams(window.location.search).get('llm') === 'off') {
    sessionStorage.setItem(KEY, 'off')
  }
}

export function agentEnabled() {
  return sessionStorage.getItem(KEY) !== 'off'
}
