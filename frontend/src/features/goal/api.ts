import { requireSession, send } from '../../api/http'

export type Picks = { roleIds: string[]; stackIds: string[]; skillIds: number[] }

/** `mandatoryFor` holds the ids of the other skills in the same list that need this one. */
export type GoalSkill = { skillId: number; name: string; mandatoryFor: number[] }

/** A chosen role or stack. */
export type Choice = { id: string; name: string }

export type Goal = { summary: string | null; roles: Choice[]; stacks: Choice[]; skills: GoalSkill[] }

const GOAL = '/api/goal'

export const SAVE_FAILED = 'Could not save your goal. Try again.'

/** Every skill that a goal made of these picks needs. Saves nothing. */
export async function previewGoal(picks: Picks): Promise<GoalSkill[]> {
  const response = await send('POST', '/api/goal/preview', picks).then(requireSession)
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  const preview: { skills: GoalSkill[] } = await response.json()
  return preview.skills
}

/** The saved goal, or null if there is none yet. */
export async function fetchGoal(): Promise<Goal | null> {
  const response = await fetch(GOAL).then(requireSession)
  if (response.status === 404) return null
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  return response.json()
}

/**
 * Creates the goal with POST, replaces it with PUT.
 * Resolves to the saved goal, or to the message to show.
 */
export async function saveGoal(
  method: 'POST' | 'PUT',
  { summary, roles, stacks, skills }: { summary: string; roles: Choice[]; stacks: Choice[]; skills: GoalSkill[] },
): Promise<Goal | string> {
  try {
    const response = await send(method, GOAL, {
      summary,
      roleIds: roles.map((role) => role.id),
      stackIds: stacks.map((stack) => stack.id),
      skillIds: skills.map((skill) => skill.skillId),
    }).then(requireSession)
    if (response.ok) return await response.json()
    // Saved meanwhile, for example in another tab
    if (response.status === 409) return 'You already have a goal. Reload the page to see it.'
    if (response.status === 400) {
      const problem: { rolesWithoutSkills?: string[]; stacksWithoutSkills?: string[] } = await response.json()
      const ids = [...(problem.rolesWithoutSkills ?? []), ...(problem.stacksWithoutSkills ?? [])]
      const names = [...roles, ...stacks].filter((choice) => ids.includes(choice.id)).map((choice) => choice.name)
      if (names.length > 0) {
        return `No skills left for ${names.join(', ')}. Remove ${names.length === 1 ? 'it' : 'them'} to save.`
      }
    }
  } catch {
    // No answer from the server: same message as any other failure
  }
  return SAVE_FAILED
}
