import type { ProfileSkill } from './api'

/** Reads the learning path, as far as it matters here. Resolves to null if there is no goal. */
export type FetchPath = () => Promise<{ groups: { steps: { skillId: number; learned: boolean }[] }[] } | null>

/** What to warn about before removing a skill, or nothing when the learning path stays as it is. */
export async function removalWarning({ skillId, name }: ProfileSkill, fetchPath: FetchPath) {
  try {
    const path = await fetchPath()
    const learned = path?.groups.some((group) => group.steps.some((step) => step.skillId === skillId && step.learned))
    if (learned) return `'${name}' is part of your goal. Removing it puts it back on your learning path.`
  } catch {
    // Without the path there is no telling, so ask all the same
    return 'This may change your learning path.'
  }
}
