// The "share something" box on top of the feed.
// Feature: Pet Posts.
'use client';

import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';
import AuthorAvatar from '@/features/posts/components/AuthorAvatar';

const SHORTCUTS = [
  { href: '/posts/new', icon: 'camera', label: 'Photo or video' },
  { href: '/ai-studio', icon: 'art', label: 'AI picture' },
  { href: '/communities', icon: 'thought', label: 'Ask a group' },
];

export default function ShareBox({ user }) {
  return (
    <section aria-label="Share something" className="card p-4">
      <div className="flex items-center gap-3">
        <AuthorAvatar author={{ id: user.id, displayName: user.fullName }} />
        <Link
          href="/posts/new"
          className="flex min-h-[48px] flex-1 items-center rounded-full bg-slate-100 px-5 text-base text-slate-600 transition hover:bg-slate-200"
        >
          What is your pet up to, {user.fullName.split(' ')[0]}?
        </Link>
      </div>
      <div className="mt-3 grid grid-cols-3 gap-1 border-t border-slate-100 pt-2">
        {SHORTCUTS.map((s) => (
          <Link
            key={s.label}
            href={s.href}
            className="flex min-h-[44px] flex-col items-center justify-center gap-1 rounded-xl px-2 py-1 text-center text-sm font-bold text-slate-700 transition hover:bg-mint-100 sm:flex-row sm:gap-2"
          >
            <Emoji name={s.icon} size={22} decorative /> {s.label}
          </Link>
        ))}
      </div>
    </section>
  );
}
