function csrfToken() {
  return document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith('XSRF-TOKEN='))
    ?.slice('XSRF-TOKEN='.length)
}

/**
 * POST, PUT and DELETE requests, which the server refuses without the CSRF token.
 * A form is sent as it is, any other body as JSON.
 */
export async function send(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: URLSearchParams | object) {
  // Any response sets the cookie, so load one if the browser has none yet.
  if (!csrfToken()) {
    await fetch('/api/account')
  }
  const headers = new Headers({ 'X-XSRF-TOKEN': csrfToken() ?? '' })
  const isForm = body instanceof URLSearchParams
  if (body && !isForm) headers.set('Content-Type', 'application/json')
  return fetch(path, { method, headers, body: isForm ? body : body && JSON.stringify(body) })
}
