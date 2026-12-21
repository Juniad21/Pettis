// Left column of the social space: shortcuts and your communities.
// Feature: Communities.
'use client';

import Link from 'next/link';
import { usePathname, useSearchParams } from 'next/navigation';
import Emoji from '@/components/ui/Emoji';
import UserAvatar from '@/components/ui/UserAvatar';
import { useAuth } from '@/lib/AuthContext';
import { topicMeta } from '@/features/communities/utils/communityFormat';
import { useSocial } from '@/features/communities/hooks/SocialHub';
import { useMessenger } from '@/features/messaging/hooks/MessengerContext';

const LINKS = [
  { href: '/posts', label: 'Feed', icon: 'camera' },
  { href: '/posts?tab=mine', label: 'My posts', icon: 'paw' },
  { href: '/posts?tab=saved', label: 'Saved', icon: 'bookmark' },
  { href: '/communities', label: 'Communities', icon: 'people' },
  { href: '/communities/messages', label: 'Chats', icon: 'chat', chats: true },
];
const MORE = [
  { href: '/ai-studio', label: 'AI pictures', icon: 'art' },
  { href: '/adoption', label: 'Adoption', icon: 'heart' },
  { href: '/play', label: 'Games', icon: 'game' },
];

/** The link of the page being shown, or undefined on pages such as /posts/new. */
function useActiveLink() {
  const pathname = usePathname();
  const tab = useSearchParams().get('tab');
  if (pathname === '/posts') return tab === 'mine' || tab === 'saved' ? `/posts?tab=${tab}` : '/posts';
  if (pathname.startsWith('/communities/messages')) return '/communities/messages';
  if (pathname.startsWith('/communities')) return '/communities';
  return undefined;
}

function Unread({ count }) {
  if (!count) return null;
  return (
    <span className="ml-auto min-w-[1.25rem] rounded-full bg-danger-600 px-1.5 text-center text-xs font-bold leading-5 text-white" aria-label={`${count} unread`}>
      {count > 99 ? '99+' : count}
    </span>
  );
}

/** Smaller screens: the same links as a bar you can slide. */
export function SocialStrip() {
  const active = useActiveLink();
  const { chatUnread } = useMessenger();
  return (
    <nav aria-label="Social pages" className="no-scrollbar -mx-4 mb-4 flex gap-2 overflow-x-auto px-4 py-1 sm:-mx-6 sm:px-6 xl:hidden">
      {LINKS.map((l) => (
        <Link
          key={l.href}
          href={l.href}
          aria-current={active === l.href ? 'page' : undefined}
          className={`flex min-h-[44px] shrink-0 items-center gap-2 rounded-full px-4 text-sm font-bold shadow-card ${
            active === l.href ? 'bg-brand-700 text-white' : 'bg-white text-slate-700'
          }`}
        >
          <Emoji name={l.icon} size={18} decorative /> {l.label}
          {l.chats && <Unread count={chatUnread} />}
        </Link>
      ))}
    </nav>
  );
}

export default function SocialRail() {
  const { user } = useAuth();
  const active = useActiveLink();
  const { chatUnread } = useMessenger();
  const { rooms } = useSocial();

  const row = 'flex min-h-[44px] items-center gap-3 rounded-xl px-3 text-sm font-bold transition';
  const item = (l) => (
    <Link
      key={l.href}
      href={l.href}
      aria-current={active === l.href ? 'page' : undefined}
      className={`${row} ${active === l.href ? 'bg-brand-700 text-white' : 'text-slate-700 hover:bg-mint-100'}`}
    >
      <Emoji name={l.icon} size={22} decorative /> {l.label}
      {l.chats && <Unread count={chatUnread} />}
    </Link>
  );

  return (
    <div className="sticky top-20 hidden max-h-[calc(100vh-6rem)] space-y-4 overflow-y-auto xl:block">
      <section className="card overflow-hidden">
        <div aria-hidden="true" className="relative h-20 overflow-hidden bg-gradient-to-br from-brand-500 to-brand-800">
          <Emoji name="dog" size={78} decorative className="absolute -bottom-6 right-12" />
          <Emoji name="cat" size={64} decorative className="absolute -bottom-5 right-2" />
        </div>
        <div className="px-4 pb-4">
          <div className="-mt-6 w-fit rounded-full ring-4 ring-white">
            <UserAvatar user={{ id: user.id, displayName: user.fullName }} size="lg" />
          </div>
          <p className="mt-2 truncate text-lg font-extrabold text-slate-900">{user.fullName}</p>
          <Link href="/posts/new" className="btn-accent mt-3 w-full">
            <Emoji name="camera" size={20} decorative /> Share a photo
          </Link>
        </div>
      </section>

      <nav aria-label="Social pages" className="card space-y-1 p-2">
        {LINKS.map(item)}
        <hr className="border-slate-100" />
        {MORE.map(item)}
      </nav>

      {rooms.length > 0 && (
        <nav aria-label="Your communities" className="card p-2">
          <p className="px-3 pb-1 pt-2 text-sm font-extrabold text-brand-900">Your communities</p>
          {rooms.map((r) => (
            <Link key={r.communityId} href={`/communities/${r.communityId}`} className={`${row} text-slate-700 hover:bg-mint-100`}>
              <Emoji name={topicMeta(r.topic).icon} size={22} decorative />
              <span className="truncate">{r.name}</span>
              <Unread count={r.unreadCount} />
            </Link>
          ))}
        </nav>
      )}
    </div>
  );
}
