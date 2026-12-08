import type { Skill } from '../catalog'
import { previewGoal, type Choice, type Goal, type GoalSkill } from './api'

/** A goal while it is being edited. */
export type Draft = {
  summary: string
  roles: Choice[]
  stacks: Choice[]
  /** Skills picked one by one. */
  skills: Skill[]
  /** Skills taken off the list, so that showing it again does not bring them back. */
  removedIds: number[]
  /** The list on screen. */
  needed?: GoalSkill[]
}

export const EMPTY_DRAFT: Draft = { summary: '', roles: [], stacks: [], skills: [], removedIds: [] }

/**
 * A saved goal only holds the final list of skills. Comparing it with what its roles and stacks
 * bring tells which skills were removed, and which were picked one by one.
 */
export async function toDraft({ summary, roles, stacks, skills }: Goal): Promise<Draft> {
  const brought =
    roles.length + stacks.length === 0
      ? []
      : await previewGoal({
          roleIds: roles.map((role) => role.id),
          stackIds: stacks.map((stack) => stack.id),
          skillIds: [],
        })
  const savedIds = new Set(skills.map((skill) => skill.skillId))
  const broughtIds = new Set(brought.map((skill) => skill.skillId))
  const extras = skills.filter((skill) => !broughtIds.has(skill.skillId))
  const extraIds = new Set(extras.map((skill) => skill.skillId))

  return {
    summary: summary ?? '',
    roles,
    stacks,
    // The parents of a picked skill come with it, so they are not picks of their own
    skills: extras
      .filter((skill) => !skill.mandatoryFor.some((id) => extraIds.has(id)))
      .map((skill) => ({ id: skill.skillId, name: skill.name })),
    removedIds: brought.filter((skill) => !savedIds.has(skill.skillId)).map((skill) => skill.skillId),
    needed: skills,
  }
}
