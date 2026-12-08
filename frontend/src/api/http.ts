function csrfToken() {
  return document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith('XSRF-TOKEN='))
    ?.slice('XSRF-TOKEN='.length)
}

/** POST and DELETE requests, which the server refuses without the CSRF token. */
export async function send(method: 'POST' | 'DELETE', path: string, form?: Record<string, string>) {
  // Any response sets the cookie, so load one if the browser has none yet.
  if (!csrfToken()) {
    await fetch('/api/account')
  }
  return fetch(path, {
    method,
    headers: { 'X-XSRF-TOKEN': csrfToken() ?? '' },
    body: form && new URLSearchParams(form),
  })
}
