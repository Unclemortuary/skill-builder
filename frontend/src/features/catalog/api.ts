import { requireSession } from '../../api/http'

export type Skill = { id: number; name: string }

/** Every skill of the catalog, sorted by name. */
export async function fetchSkills(): Promise<Skill[]> {
  const response = await fetch('/api/catalog/skills').then(requireSession)
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  return response.json()
}
