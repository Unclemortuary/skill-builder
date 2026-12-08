import { requireSession, send } from '../../api/http'

export type Level = 'BASIC' | 'INTERMEDIATE' | 'ADVANCED' | 'EXPERT'

/** `source` is PROFILE for a skill entered or edited here, LEARNING for one ticked on the learning path. */
export type ProfileSkill = {
  skillId: number
  name: string
  level: Level
  years: number
  source: 'PROFILE' | 'LEARNING'
}

/** What the user has entered for a skill. Years stay as typed until saved. */
export type Entry = { level: Level; years: string }

const SKILLS = '/api/profile/skills'

export async function fetchProfileSkills(): Promise<ProfileSkill[]> {
  const response = await fetch(SKILLS).then(requireSession)
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  return response.json()
}

// An empty field must not turn into 0 years
const values = ({ level, years }: Entry) => ({ level, years: years === '' ? null : Number(years) })

/** Resolves to the message to show, or to nothing when the list should be reloaded. */
async function save(request: Promise<Response>) {
  try {
    const response = await request.then(requireSession)
    // 404: an edited skill was removed meanwhile, so reloading the list is all that is left to do
    if (response.ok || response.status === 404) return
    // Years are the only value the user types
    if (response.status === 400) return 'Enter a valid number of years.'
    if (response.status === 409) return 'This skill is already in your profile.'
  } catch {
    // No answer from the server: same message as any other failure
  }
  return 'Could not save the skill. Try again.'
}

export function addSkill(skillId: number, entry: Entry) {
  return save(send('POST', SKILLS, { skillId, ...values(entry) }))
}

export function updateSkill(skillId: number, entry: Entry) {
  return save(send('PUT', `${SKILLS}/${skillId}`, values(entry)))
}

/** Resolves to the message to show, or to nothing when the skill is gone. */
export async function removeSkill(skillId: number) {
  try {
    const response = await send('DELETE', `${SKILLS}/${skillId}`).then(requireSession)
    // 404: it was removed already, for example in another tab
    if (response.ok || response.status === 404) return
  } catch {
    // No answer from the server: same message as any other failure
  }
  return 'Could not remove the skill. Try again.'
}
