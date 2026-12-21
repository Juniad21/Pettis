import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';

/** The small red number next to Messages and Notifications. */
export function CountBadge({ count }) {
  if (!count) return null;
  return (
    <span
      className="inline-flex h-5 min-w-[1.25rem] items-center justify-center rounded-full bg-danger-600 px-1 text-xs font-bold text-white"
      aria-label={`${count} unread`}
    >
      {count > 99 ? '99+' : count}
    </span>
  );
}

export function badgeCount(item, unread) {
  if (item.badge === 'chat') return unread.chat;
  if (item.badge === 'bell') return unread.bell;
  return 0;
}

/** One link inside a menu: icon, title and a one-line description. */
export default function NavLink({ item, active, unread, onSelect, role }) {
  return (
    <Link
      href={item.href}
      role={role}
      tabIndex={role ? -1 : undefined}
      aria-current={active ? 'page' : undefined}
      onClick={onSelect}
      className={`flex min-h-[56px] items-center gap-3 rounded-2xl px-3 py-2 transition focus-visible:bg-mint-100 focus-visible:ring-offset-0 ${
        active ? 'bg-brand-100 text-brand-900' : 'text-slate-700 hover:bg-mint-50'
      }`}
    >
      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-mint-100">
        <Emoji name={item.icon} size={22} decorative />
      </span>
      <span className="min-w-0 flex-1">
        <span className="flex items-center gap-2 text-sm font-bold">
          {item.label}
          <CountBadge count={badgeCount(item, unread)} />
        </span>
        <span className="block text-xs text-slate-600">{item.description}</span>
      </span>
      {active && <Emoji name="paw" size={16} label="You are here" />}
    </Link>
  );
}
