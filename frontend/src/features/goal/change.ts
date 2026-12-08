import { fetchGoal, type GoalSkill } from './api'

/** Reads the skills of the user's profile, as far as they matter here. */
export type FetchProfileSkills = () => Promise<{ skillId: number }[]>

/**
 * Compares the skills about to be saved with those of the saved goal. Resolves to nothing when there
 * is no saved goal or the skills are the same, otherwise to the names of the new ones that the user
 * has learned already, which may be none.
 */
export async function learnedIfSkillsChange(
  skills: GoalSkill[],
  fetchProfileSkills: FetchProfileSkills,
): Promise<string[] | undefined> {
  const saved = await fetchGoal()
  if (!saved) return
  const savedIds = new Set(saved.skills.map((skill) => skill.skillId))
  if (savedIds.size === skills.length && skills.every((skill) => savedIds.has(skill.skillId))) return
  const profileIds = new Set((await fetchProfileSkills()).map((skill) => skill.skillId))
  return skills.filter((skill) => profileIds.has(skill.skillId)).map((skill) => skill.name)
}
