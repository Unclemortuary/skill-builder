import type { Entry, Level } from './api'

export const LEVEL_NAMES: Record<Level, string> = {
  BASIC: 'Basic',
  INTERMEDIATE: 'Intermediate',
  ADVANCED: 'Advanced',
  EXPERT: 'Expert',
}

/** What a newly chosen skill starts with. */
export const NEW_ENTRY: Entry = { level: 'BASIC', years: '0' }
