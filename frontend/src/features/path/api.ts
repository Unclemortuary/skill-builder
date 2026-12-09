import { requireSession } from '../../api/http'

/** `parentId`: the skill to learn first, null if there is none. */
export type Step = { skillId: number; name: string; parentId: number | null; learned: boolean }

export type Group = { id: string; name: string; steps: Step[] }

export type LearningPath = { complete: boolean; groups: Group[] }

/** The learning path, or null if there is no goal yet. */
export async function fetchPath(): Promise<LearningPath | null> {
  const response = await fetch('/api/path').then(requireSession)
  if (response.status === 404) return null
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  return response.json()
}
