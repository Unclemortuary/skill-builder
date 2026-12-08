import { useEffect, useState } from 'react'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { agentEnabled } from './agentSwitch'
import { ChatTranscript } from './ChatTranscript'
import { fetchChat, type Chat, type ChatMessage, type DraftItem } from './chatApi'
import { Onboarding, type Picked } from './Onboarding'
import { OnboardingChat, type ChatEnd } from './OnboardingChat'

type Phase =
  | { name: 'loading' }
  | { name: 'chat'; chat: Chat }
  // The assistant is done, or is not used: the user checks the draft and adds what is missing by hand
  | { name: 'manual'; transcript: ChatMessage[]; draft: DraftItem[]; notice?: string }

const STOPPED = 'The assistant stopped. You can continue by hand.'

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

  if (phase.name === 'loading') return <Skeleton visible={showSkeleton} />

  if (phase.name === 'chat') {
    return (
      <OnboardingChat
        messages={phase.chat.messages}
        fileName={phase.chat.fileName}
        onEnded={(end) => setPhase(afterChat(end))}
      />
    )
  }

  return (
    <Onboarding
      initial={phase.draft.map(toPicked)}
      intro={
        phase.transcript.length > 0 || phase.notice ? (
          <div className="mb-6 max-w-xl space-y-4">
            {phase.transcript.length > 0 && <ChatTranscript messages={phase.transcript} />}
            {phase.notice && <p role="status">{phase.notice}</p>}
          </div>
        ) : undefined
      }
      onSaved={onSaved}
      onDone={onDone}
    />
  )
}

function afterLoad(chat: Chat): Phase {
  const started = chat.messages.some((message) => message.role === 'AGENT')
  if (chat.status === 'DONE') {
    const closing = chat.messages.filter((message) => message.role === 'AGENT').at(-1)
    return { name: 'manual', transcript: chat.messages, draft: closing?.skills ?? [] }
  }
  if (chat.status === 'FAILED') {
    // A chat that never got an answer leaves no trace: the user just enters skills by hand
    return started ? { name: 'manual', transcript: chat.messages, draft: [], notice: STOPPED } : MANUAL
  }
  return { name: 'chat', chat }
}

function afterChat({ messages, draft, stopped }: ChatEnd): Phase {
  if (!stopped) return { name: 'manual', transcript: messages, draft }
  const started = messages.some((message) => message.role === 'AGENT') || draft.length > 0
  return started
    ? { name: 'manual', transcript: messages, draft, notice: STOPPED }
    : { name: 'manual', transcript: [], draft: [] }
}

function toPicked(item: DraftItem): Picked {
  return { skill: { id: item.skillId, name: item.name }, entry: { level: item.level, years: String(item.years) } }
}
