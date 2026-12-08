import { send } from '../../api/http'

export type Account = { id: string; email: string }

const unexpected = (response: Response) => new Error(`Unexpected status ${response.status}`)

/** Null when nobody is logged in. */
export async function fetchAccount(): Promise<Account | null> {
  const response = await fetch('/api/account')
  if (response.status === 401) return null
  if (!response.ok) throw unexpected(response)
  return response.json()
}

async function signIn(token: string) {
  const response = await send('POST', '/api/session', new URLSearchParams({ token }))
  if (response.status === 401) return false
  if (!response.ok) throw unexpected(response)
  return true
}

const signingIn = new Map<string, Promise<boolean>>()

/**
 * A token works once, but React's development mode runs effects twice. Both runs
 * share one request, so the second cannot find the token already used up.
 * False when the link no longer works.
 */
export function signInOnce(token: string) {
  let attempt = signingIn.get(token)
  if (!attempt) {
    attempt = signIn(token).finally(() => signingIn.delete(token))
    signingIn.set(token, attempt)
  }
  return attempt
}

export async function logOut() {
  const response = await send('DELETE', '/api/session')
  if (!response.ok) throw unexpected(response)
}
