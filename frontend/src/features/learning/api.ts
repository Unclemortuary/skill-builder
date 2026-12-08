import { requireSession, send } from '../../api/http'
import type { LearningPath } from '../path'

/**
 * Ticks or unticks a step. Resolves to the path after the change, to 'outdated' when the page no
 * longer matches what is saved and has to be reloaded, or to nothing when the change failed.
 */
export async function setLearned(skillId: number, learned: boolean): Promise<LearningPath | 'outdated' | undefined> {
  try {
    const response = await send(learned ? 'PUT' : 'DELETE', `/api/learning/steps/${skillId}/learned`).then(
      requireSession,
    )
    // The goal or the skills profile was changed meanwhile, for example in another tab
    if (response.status === 404 || response.status === 409) return 'outdated'
    if (response.ok) {
      const progress: { path: LearningPath } = await response.json()
      return progress.path
    }
  } catch {
    // No answer from the server: same as any other failure
  }
}
