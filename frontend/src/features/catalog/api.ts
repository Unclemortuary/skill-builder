import { requireSession } from '../../api/http'

export type Skill = { id: number; name: string }

/** A skill as the catalog has it. `parentId`: the skill to learn first, null if there is none. */
export type CatalogSkill = Skill & { parentId: number | null }

export type RoleOrStack = { id: string; name: string; skillIds: number[] }

async function fetchList<T>(path: string): Promise<T[]> {
  const response = await fetch(path).then(requireSession)
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  return response.json()
}

/** Every skill of the catalog, sorted by name. */
export const fetchSkills = () => fetchList<CatalogSkill>('/api/catalog/skills')

/** Every role, sorted by name. */
export const fetchRoles = () => fetchList<RoleOrStack>('/api/catalog/roles')

/** Every stack, sorted by name. */
export const fetchStacks = () => fetchList<RoleOrStack>('/api/catalog/stacks')
