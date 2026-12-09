function csrfToken() {
  return document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith('XSRF-TOKEN='))
    ?.slice('XSRF-TOKEN='.length)
}

/**
 * For responses to requests that need a login. Once the login has ended, loads the page again,
 * which shows that the user is signed out, and never resolves, so that no error appears meanwhile.
 */
export function requireSession(response: Response) {
  if (response.status !== 401) return response
  window.location.reload()
  return new Promise<never>(() => {})
}

/**
 * POST, PUT and DELETE requests, which the server refuses without the CSRF token.
 * A form (URL-encoded or multipart) is sent as it is, any other body as JSON.
 */
export async function send(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: URLSearchParams | FormData | object) {
  // Any response sets the cookie, so load one if the browser has none yet.
  if (!csrfToken()) {
    await fetch('/api/account')
  }
  const headers = new Headers({ 'X-XSRF-TOKEN': csrfToken() ?? '' })
  const isForm = body instanceof URLSearchParams || body instanceof FormData
  if (body && !isForm) headers.set('Content-Type', 'application/json')
  return fetch(path, { method, headers, body: isForm ? body : body && JSON.stringify(body) })
}
