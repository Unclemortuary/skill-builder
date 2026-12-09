import { useEffect, useRef, useState } from 'react'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { agentEnabled, rememberAgentUnavailable } from './agentSwitch'
import { ChatTranscript } from './ChatTranscript'
import { fetchChat, type Chat, type ChatMessage, type DraftItem } from './chatApi'
import { Onboarding, type Picked } from './Onboarding'
import { OnboardingChat, type ChatEnd } from './OnboardingChat'

type Phase =
  | { name: 'loading' }
  // `load` changes whenever the chat is loaded again, which starts the chat screen anew
  | { name: 'chat'; chat: Chat; load: number; notice?: string }
  // The assistant is done, or is not used: the user checks the draft and adds what is missing by hand
  | { name: 'manual'; transcript: ChatMessage[]; fileName?: string; draft: DraftItem[]; notice?: string }

const STOPPED = 'The assistant stopped. You can continue by hand.'
const CONNECTION_LOST = 'The connection was lost. Send another message to continue.'
/** The most messages a chat takes. It cannot go on after that, whatever the assistant answered. */
const MAX_USER_MESSAGES = 10

const MANUAL: Phase = { name: 'manual', transcript: [], draft: [] }

type Props = {
  /** At least one skill has just been saved. */
  onSaved: () => void
  /** Nothing is left to save. `savedAny` is false if every pick was removed before one was saved. */
  onDone: (savedAny: boolean) => void
}

/** The first skills of an empty profile: a chat with the assistant, or entering them by hand. */
export function OnboardingFlow({ onSaved, onDone }: Props) {
  const [phase, setPhase] = useState<Phase>(agentEnabled() ? { name: 'loading' } : MANUAL)
  const showSkeleton = useSpinDelay(phase.name === 'loading')
  const loads = useRef(0)

  useEffect(() => {
    if (!agentEnabled()) return
    let left = false
    fetchChat().then(
      (chat) => {
        if (!left) setPhase(afterLoad(chat))
      },
      // Without the chat there is nothing to say: entering by hand is always possible
      () => {
        if (!left) setPhase(MANUAL)
      },
    )
    return () => {
      left = true
    }
  }, [])

  // The screen no longer knows how the chat stands, so it shows the chat as the server has it
  function reload() {
    setPhase({ name: 'loading' })
    fetchChat().then(
      (chat) => setPhase(afterLost(chat, ++loads.current)),
      () => setPhase(MANUAL),
    )
  }

  if (phase.name === 'loading') return <Skeleton visible={showSkeleton} />

  if (phase.name === 'chat') {
    return (
      <OnboardingChat
        key={phase.load}
        messages={phase.chat.messages}
        fileName={phase.chat.fileName}
        notice={phase.notice}
        onEnded={(end) => setPhase(afterChat(end))}
        onLost={reload}
      />
    )
  }

  return (
    <Onboarding
      initial={phase.draft.map(toPicked)}
      intro={
        phase.transcript.length > 0 || phase.notice ? (
          <div className="mb-6 max-w-xl space-y-4">
            {phase.transcript.length > 0 && <ChatTranscript messages={phase.transcript} fileName={phase.fileName} />}
            {phase.notice && <p role="status">{phase.notice}</p>}
          </div>
        ) : undefined
      }
      onSaved={onSaved}
      onDone={onDone}
    />
  )
}

function afterLoad(chat: Chat, load = 0): Phase {
  const started = chat.messages.some((message) => message.role === 'AGENT')
  const userMessages = chat.messages.filter((message) => message.role === 'USER').length
  if (chat.status === 'OPEN' && userMessages >= MAX_USER_MESSAGES) {
    return { name: 'manual', transcript: chat.messages, fileName: chat.fileName, draft: [], notice: STOPPED }
  }
  if (chat.status === 'DONE') {
    const closing = chat.messages.filter((message) => message.role === 'AGENT').at(-1)
    return { name: 'manual', transcript: chat.messages, fileName: chat.fileName, draft: closing?.skills ?? [] }
  }
  if (chat.status === 'FAILED') {
    // A chat that never got an answer leaves no trace: the user just enters skills by hand
    return started
      ? { name: 'manual', transcript: chat.messages, fileName: chat.fileName, draft: [], notice: STOPPED }
      : MANUAL
  }
  return { name: 'chat', chat, load }
}

/** After a turn whose outcome the screen did not see. What the server has is what counts. */
function afterLost(chat: Chat, load: number): Phase {
  if (chat.status === 'NONE') {
    // The first message was not taken, and the server keeps no trace of that, so the tab remembers it
    rememberAgentUnavailable()
    return MANUAL
  }
  const phase = afterLoad(chat, load)
  const unanswered = chat.messages.at(-1)?.role === 'USER'
  return phase.name === 'chat' && unanswered ? { ...phase, notice: CONNECTION_LOST } : phase
}

function afterChat({ messages, fileName, draft, stopped }: ChatEnd): Phase {
  if (!stopped) return { name: 'manual', transcript: messages, fileName, draft }
  const started = messages.some((message) => message.role === 'AGENT') || draft.length > 0
  return started
    ? { name: 'manual', transcript: messages, fileName, draft, notice: STOPPED }
    : { name: 'manual', transcript: [], draft: [] }
}

function toPicked(item: DraftItem): Picked {
  return { skill: { id: item.skillId, name: item.name }, entry: { level: item.level, years: String(item.years) } }
}
