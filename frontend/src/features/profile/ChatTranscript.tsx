import type { ChatMessage } from './chatApi'

/** The messages of the chat, the assistant's on one side and the user's on the other. */
export function ChatTranscript({ messages }: { messages: ChatMessage[] }) {
  return (
    <ul className="space-y-3">
      {messages.map((message, index) => (
        <li
          key={index}
          className={
            message.role === 'USER'
              ? 'ml-auto w-fit max-w-[85%] whitespace-pre-wrap rounded-md bg-san-marino-100 px-4 py-3'
              : 'mr-auto w-fit max-w-[85%] whitespace-pre-wrap rounded-md border border-san-marino-200 px-4 py-3'
          }
        >
          <span className="sr-only">{message.role === 'USER' ? 'You: ' : 'Assistant: '}</span>
          {message.text}
        </li>
      ))}
    </ul>
  )
}
