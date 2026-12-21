// One message in a simple chat.
// Feature: Messages and group chat.
import DateTimeBadge from '@/components/ui/DateTimeBadge';

/** Same bubble style as the AI assistant page: mine on the right in brand green, theirs on the left in white. */
export default function MessageBubble({ message, showSeen }) {
  const mine = message.mine;
  return (
    <div className={`flex ${mine ? 'justify-end' : 'justify-start'}`}>
      <div className="max-w-[85%] sm:max-w-[70%]">
        <div
          className={`rounded-2xl px-4 py-2 text-sm leading-relaxed shadow-sm ${
            mine ? 'rounded-br-md bg-brand-700 text-white' : 'rounded-bl-md bg-white text-slate-700 ring-1 ring-black/5'
          } ${message.pending ? 'opacity-70' : ''}`}
        >
          <p className="whitespace-pre-wrap break-words">{message.body}</p>
        </div>
        <div className={`mt-1 text-sm text-slate-600 ${mine ? 'text-right' : ''}`}>
          {message.pending ? 'Sending…' : <DateTimeBadge value={message.createdAt} variant="text" />}
          {showSeen && message.readAt ? ' · Seen' : ''}
        </div>
      </div>
    </div>
  );
}
