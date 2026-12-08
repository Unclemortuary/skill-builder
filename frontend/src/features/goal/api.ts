import { requireSession, send } from '../../api/http'

export type Picks = { roleIds: string[]; stackIds: string[]; skillIds: number[] }

/** `mandatoryFor` holds the ids of the other skills in the same list that need this one. */
export type GoalSkill = { skillId: number; name: string; mandatoryFor: number[] }

/** Every skill that a goal made of these picks needs. Saves nothing. */
export async function previewGoal(picks: Picks): Promise<GoalSkill[]> {
  const response = await send('POST', '/api/goal/preview', picks).then(requireSession)
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  const preview: { skills: GoalSkill[] } = await response.json()
  return preview.skills
}
