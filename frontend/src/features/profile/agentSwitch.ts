const OFF = 'llm'
const UNAVAILABLE = 'llm-unavailable'

/**
 * Opening the app with ?llm=off hides the assistant. It is remembered for the rest of the browser tab,
 * so that it survives signing in and moving between pages. Call it once, when the app starts.
 */
export function rememberAgentSwitch() {
  if (new URLSearchParams(window.location.search).get('llm') === 'off') {
    sessionStorage.setItem(OFF, 'off')
  }
}

/**
 * The assistant cannot take a first message, for example because its limit is reached. The server keeps
 * no trace of that, so it is remembered for the rest of the browser tab: a reload goes to manual entry.
 */
export function rememberAgentUnavailable() {
  sessionStorage.setItem(UNAVAILABLE, 'true')
}

export function agentEnabled() {
  return sessionStorage.getItem(OFF) !== 'off' && sessionStorage.getItem(UNAVAILABLE) !== 'true'
}
