import { flushSync } from 'react-dom'

/**
 * Applies a state change with a short animation: items that appear fade in, items that go fade out,
 * and the rest move to their new place. Items take part when they have a `viewTransitionName`,
 * which has to be unique on the page.
 */
export function animate(update: () => void) {
  if (!document.startViewTransition) return update()
  // A change that comes quickly after skips the animation of this one. The change itself is still made.
  document.startViewTransition(() => flushSync(update)).ready.catch(() => {})
}
