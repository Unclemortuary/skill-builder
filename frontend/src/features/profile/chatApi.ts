import { readEvents } from '../../api/sse'
import { requireSession, send } from '../../api/http'
import type { Level } from './api'

/** A skill the assistant proposes. The id, name and parent are the catalog's. */
export type DraftItem = { skillId: number; name: string; parentId: number | null; level: Level; years: number }

export type ChatMessage = { role: 'USER' | 'AGENT'; text: string; skills?: DraftItem[] }

/** NONE: the chat has not started. DONE: the assistant has finished. FAILED: the assistant stopped. */
export type Chat = { status: 'NONE' | 'OPEN' | 'DONE' | 'FAILED'; fileName?: string; messages: ChatMessage[] }

/**
 * What happens during one turn. `unavailable`: the assistant stopped, and the server has closed the chat.
 * `lost`: from here the state of the chat cannot be told, for example because the connection broke or
 * the chat was closed already. The chat has to be loaded again.
 */
export type TurnEvent =
  | { type: 'question'; text: string }
  | { type: 'skill'; skill: DraftItem }
  | { type: 'done'; text: string }
  | { type: 'unavailable' }
  | { type: 'lost' }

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
const STILL_REPLYING = 'The assistant is still replying. Try again in a moment.'
const COULD_NOT_SEND = 'Could not send your message. Try again.'

/**
 * Sends one message, and passes on the events of the turn as they arrive.
 *
 * A message that was not taken, and can be sent again, resolves to the text to show. A chat that
 * cannot go on, because it is finished or the assistant has reached its limit of the day, ends with `lost`,
 * and so does a connection that breaks during the turn.
 */
export async function sendMessage(
  text: string,
  file: File | null,
  onEvent: (event: TurnEvent) => void,
): Promise<string | undefined> {
  const form = new FormData()
  form.append('text', text)
  if (file) form.append('file', file)
  let response: Response
  try {
    response = await send('POST', CHAT, form).then(requireSession)
  } catch {
    return COULD_NOT_SEND
  }
  if (!response.ok) {
    const problem = await problemToShow(response)
    if (problem) return problem
    onEvent({ type: 'lost' })
    return undefined
  }

  let ended = false
  try {
    for await (const { event, data } of readEvents(response)) {
      const parsed = turnEvent(event, data)
      if (!parsed) continue
      onEvent(parsed)
      if (parsed.type !== 'skill') ended = true
    }
  } catch {
    // The connection broke: reported below, like a stream that stops early
  }
  if (!ended) onEvent({ type: 'lost' })
  return undefined
}

/** The text for a refusal that the user can answer by trying again, if it is one. */
async function problemToShow(response: Response): Promise<string | undefined> {
  if (REFUSALS[response.status]) return REFUSALS[response.status]
  if (response.status >= 500) return COULD_NOT_SEND
  // A turn that is still running, as opposed to the limit of the day
  if (response.status === 429 && (await response.json().catch(() => null))?.reason === 'TURN_RUNNING') {
    return STILL_REPLYING
  }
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
