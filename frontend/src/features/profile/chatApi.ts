import { readEvents } from '../../api/sse'
import { requireSession, send } from '../../api/http'
import type { Level } from './api'

/** A skill the assistant proposes. The id, name and parent are the catalog's. */
export type DraftItem = { skillId: number; name: string; parentId: number | null; level: Level; years: number }

export type ChatMessage = { role: 'USER' | 'AGENT'; text: string; skills?: DraftItem[] }

/** NONE: the chat has not started. DONE: the assistant has finished. FAILED: the assistant stopped. */
export type Chat = { status: 'NONE' | 'OPEN' | 'DONE' | 'FAILED'; fileName?: string; messages: ChatMessage[] }

/** What the assistant sends during one turn. `unavailable` ends the chat. */
export type TurnEvent =
  | { type: 'question'; text: string }
  | { type: 'skill'; skill: DraftItem }
  | { type: 'done'; text: string }
  | { type: 'unavailable' }

export const MAX_TEXT_LENGTH = 10_000
export const MAX_FILE_BYTES = 10 * 1024 * 1024

const CHAT = '/api/profile/chat'

export async function fetchChat(): Promise<Chat> {
  const response = await fetch(CHAT).then(requireSession)
  if (!response.ok) throw new Error(`Unexpected status ${response.status}`)
  return response.json()
}

const REFUSALS: Record<number, string> = {
  400: 'Write a message of up to 10,000 characters.',
  413: 'The file is too large. Attach a PDF of up to 10 MB and 20 pages.',
  415: 'The file could not be read. Attach a PDF without a password.',
}

/**
 * Sends one message, and passes on the events of the turn as they arrive. A message that cannot be accepted,
 * but can be fixed, resolves to the text to show. Anything else that goes wrong, such as a limit being reached
 * or a broken connection, is reported as `unavailable`: the assistant has stopped.
 */
export async function sendMessage(
  text: string,
  file: File | null,
  onEvent: (event: TurnEvent) => void,
): Promise<string | undefined> {
  const form = new FormData()
  form.append('text', text)
  if (file) form.append('file', file)
  let ended = false
  try {
    const response = await send('POST', CHAT, form).then(requireSession)
    if (!response.ok) {
      const problem = REFUSALS[response.status]
      if (problem) return problem
      throw new Error(`Unexpected status ${response.status}`)
    }
    for await (const { event, data } of readEvents(response)) {
      const parsed = turnEvent(event, data)
      if (!parsed) continue
      onEvent(parsed)
      if (parsed.type !== 'skill') ended = true
    }
  } catch {
    // The connection broke: the same as the assistant stopping
  }
  if (!ended) onEvent({ type: 'unavailable' })
  return undefined
}

function turnEvent(event: string, data: string): TurnEvent | undefined {
  switch (event) {
    case 'question':
      return { type: 'question', text: JSON.parse(data).text }
    case 'skill':
      return { type: 'skill', skill: JSON.parse(data) }
    case 'done':
      return { type: 'done', text: JSON.parse(data).text }
    case 'unavailable':
      return { type: 'unavailable' }
  }
}
