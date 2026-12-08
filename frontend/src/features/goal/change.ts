import { fetchProfileSkills } from '../profile'
import { fetchGoal, type GoalSkill } from './api'

/**
 * Compares the skills about to be saved with those of the saved goal. Resolves to nothing when there
 * is no saved goal or the skills are the same, otherwise to the names of the new ones that the user
 * has learned already, which may be none.
 */
export async function learnedIfSkillsChange(skills: GoalSkill[]): Promise<string[] | undefined> {
  const saved = await fetchGoal()
  if (!saved) return
  const savedIds = new Set(saved.skills.map((skill) => skill.skillId))
  if (savedIds.size === skills.length && skills.every((skill) => savedIds.has(skill.skillId))) return
  const profileIds = new Set((await fetchProfileSkills()).map((skill) => skill.skillId))
  return skills.filter((skill) => profileIds.has(skill.skillId)).map((skill) => skill.name)
}
