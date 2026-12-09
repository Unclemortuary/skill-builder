import { useState } from 'react'
import { Button } from '../../shared/Button'
import { Spinner } from '../../shared/Spinner'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { LEVEL_NAMES } from './levels'
import { ChatTranscript } from './ChatTranscript'
import { MAX_FILE_BYTES, MAX_TEXT_LENGTH, sendMessage, type ChatMessage, type DraftItem } from './chatApi'

/** How a chat ended. `stopped`: the assistant failed, and the chat is over without a closing message. */
export type ChatEnd = { messages: ChatMessage[]; fileName?: string; draft: DraftItem[]; stopped: boolean }

type Props = {
  /** The chat as it is on the server: nothing yet, or an open chat that was reloaded. */
  messages: ChatMessage[]
  fileName?: string
  /** Shown above the message box. */
  notice?: string
  onEnded: (end: ChatEnd) => void
  /** The screen cannot tell how the chat stands any more: show the chat as the server has it. */
  onLost: () => void
}

/** Chatting with the assistant about the user's experience, until it has a draft or stops. */
export function OnboardingChat({
  messages: initialMessages,
  fileName: initialFileName,
  notice,
  onEnded,
  onLost,
}: Props) {
  const [messages, setMessages] = useState(initialMessages)
  const [fileName, setFileName] = useState(initialFileName)
  const [draft, setDraft] = useState<DraftItem[]>([])
  const [text, setText] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [fileInputKey, setFileInputKey] = useState(0)
  const [waiting, setWaiting] = useState(false)
  const [problem, setProblem] = useState(notice)
  const showSpinner = useSpinDelay(waiting)

  async function submit() {
    const message = text.trim()
    if (message === '' && !file) return
    if (message.length > MAX_TEXT_LENGTH) return setProblem('The message is too long.')
    if (file && file.size > MAX_FILE_BYTES) return setProblem('The file is too large. Attach a PDF of up to 10 MB.')

    setWaiting(true)
    setProblem(undefined)
    // Kept on this side until the turn ends, so that it can be told apart from what is already stored
    let transcript: ChatMessage[] = [...messages, { role: 'USER', text: message }]
    const received: DraftItem[] = []
    setMessages(transcript)
    // Set while the events arrive, which the compiler cannot follow
    const result: { end?: ChatEnd; lost?: boolean } = {}

    const refusal = await sendMessage(message, file, (event) => {
      if (event.type === 'skill') {
        received.push(event.skill)
        setDraft([...received])
      } else if (event.type === 'question') {
        transcript = [...transcript, { role: 'AGENT', text: event.text }]
        setMessages(transcript)
      } else if (event.type === 'done') {
        result.end = {
          messages: [...transcript, { role: 'AGENT', text: event.text, skills: received }],
          fileName: fileName ?? file?.name,
          draft: received,
          stopped: false,
        }
      } else if (event.type === 'unavailable') {
        result.end = { messages: transcript, fileName: fileName ?? file?.name, draft: received, stopped: true }
      } else {
        result.lost = true
      }
    })

    if (result.end) return onEnded(result.end)
    if (result.lost) return onLost()
    if (refusal) {
      // Nothing was stored, so the message goes back to the box to be fixed
      setMessages(messages)
      setProblem(refusal)
    } else {
      // The server has the message, so it is not kept in the box
      setText('')
      if (file) {
        setFileName(file.name)
        setFile(null)
        setFileInputKey(fileInputKey + 1)
      }
    }
    setWaiting(false)
  }

  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">Tell me about yourself</h1>
      <p className="mb-6 text-san-marino-800">
        I'm glad you are here! Describe what you are already good at, and attach your CV as a PDF if you like.
      </p>
      <div className="max-w-xl">
        {messages.length > 0 && (
          <div className="mb-6">
            <ChatTranscript messages={messages} fileName={fileName ?? file?.name} />
          </div>
        )}
        {draft.length > 0 && (
          <ul aria-label="Your skills so far" className="mb-6 max-w-control space-y-2">
            {draft.map((item) => (
              <li key={item.skillId} className="rounded-md border border-san-marino-200 px-4 py-3">
                <span className="font-semibold">{item.name}</span>
                <span className="text-san-marino-800">
                  {' '}
                  · {LEVEL_NAMES[item.level]} · {item.years} {item.years === 1 ? 'year' : 'years'}
                </span>
              </li>
            ))}
          </ul>
        )}
        <div role="status" className="mb-6 flex h-6 items-center gap-3 text-san-marino-800">
          {showSpinner && (
            <>
              <Spinner />
              The assistant is working
            </>
          )}
        </div>
        <fieldset disabled={waiting}>
          <label className="mb-3 block">
            <span className="mb-1 block text-sm font-medium">Your message</span>
            <textarea
              value={text}
              onChange={(event) => setText(event.target.value)}
              rows={5}
              maxLength={MAX_TEXT_LENGTH}
              className="w-full rounded-md border border-san-marino-300 bg-white px-3 py-2 focus-visible:outline-2 focus-visible:outline-san-marino-800"
            />
          </label>
          {fileName ? (
            <p className="mb-3 text-sm text-san-marino-800">Attached: {fileName}</p>
          ) : (
            <label className="mb-3 block">
              <span className="mb-1 block text-sm font-medium">CV or other PDF (optional)</span>
              <input
                key={fileInputKey}
                type="file"
                accept="application/pdf"
                onChange={(event) => setFile(event.target.files?.[0] ?? null)}
                className="block w-full text-sm file:mr-3 file:cursor-pointer file:rounded-md file:border file:border-san-marino-300 file:bg-white file:px-3 file:py-2"
              />
            </label>
          )}
          {problem && (
            <p role="alert" className="mb-3 text-sm text-danger">
              {problem}
            </p>
          )}
          <Button loading={waiting} onClick={submit}>
            Send
          </Button>
        </fieldset>
      </div>
    </>
  )
}
