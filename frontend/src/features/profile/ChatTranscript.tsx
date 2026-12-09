import type { ChatMessage } from './chatApi'

type Props = {
  messages: ChatMessage[]
  /** The PDF of the chat. It is shown in place of the text of the message that has only the PDF. */
  fileName?: string
}

/** The messages of the chat, the assistant's on one side and the user's on the other. */
export function ChatTranscript({ messages, fileName }: Props) {
  return (
    <ul className="space-y-1">
      {messages.map((message, index) => (
        <li key={index} className={`chat ${message.role === 'USER' ? 'chat-end' : 'chat-start'}`}>
          <div
            className={`chat-bubble whitespace-pre-wrap ${message.role === 'USER' ? 'chat-bubble-secondary' : ''}`}
          >
            <span className="sr-only">{message.role === 'USER' ? 'You: ' : 'Assistant: '}</span>
            {message.text === '' && fileName ? `Attached: ${fileName}` : message.text}
          </div>
        </li>
      ))}
    </ul>
  )
}
