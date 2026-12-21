// The row of round stories above the feed.
// Feature: Pet Posts.
'use client';

import Link from 'next/link';
import { useCallback, useEffect, useState } from 'react';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';
import MomentViewer from '@/features/posts/components/MomentViewer';
import { readSeen, saveSeen } from '@/features/posts/utils/moments';

/** One circle per author. A coloured ring means: something in here is new for you. */
export default function MomentsRow({ groups }) {
  const [seen, setSeen] = useState(() => new Set());
  const [openAt, setOpenAt] = useState(null);

  useEffect(() => setSeen(readSeen()), []);

  const markSeen = useCallback((postId) => {
    setSeen((old) => {
      if (old.has(postId)) return old;
      const next = new Set(old).add(postId);
      saveSeen(next);
      return next;
    });
  }, []);

  return (
    <section aria-label="Moments from pet owners" className="card p-4">
      <ul className="no-scrollbar flex gap-4 overflow-x-auto">
        <li className="w-20 shrink-0 text-center">
          <Link href="/posts/new" className="block rounded-2xl">
            <span className="mx-auto flex h-[72px] w-[72px] items-center justify-center rounded-full border-2 border-dashed border-brand-400 bg-mint-100">
              <Emoji name="plus" size={26} decorative />
            </span>
            <span className="mt-1 block truncate text-sm font-bold text-slate-800">Add yours</span>
          </Link>
        </li>
        {groups.map((group, index) => {
          const isNew = group.posts.some((p) => !seen.has(p.id));
          const cover = group.posts[0].media.find((m) => m.type !== 'VIDEO');
          return (
            <li key={group.author.id} className="w-20 shrink-0 text-center">
              <button
                type="button"
                onClick={() => setOpenAt(index)}
                aria-label={`Moments of ${group.author.displayName}${isNew ? ', new' : ''}`}
                className="group block w-full rounded-2xl"
              >
                <span
                  className={`mx-auto block h-[72px] w-[72px] rounded-full p-[3px] transition group-hover:scale-105 ${
                    isNew ? 'bg-gradient-to-tr from-accent-500 via-pink-600 to-brand-500' : 'bg-slate-300'
                  }`}
                >
                  <SafeImage
                    src={cover?.url}
                    fallbackEmoji="clapper"
                    className="h-full w-full rounded-full ring-[3px] ring-white"
                  />
                </span>
                <span className={`mt-1 block truncate text-sm ${isNew ? 'font-bold text-slate-900' : 'text-slate-600'}`}>
                  {group.author.displayName.split(' ')[0]}
                </span>
              </button>
            </li>
          );
        })}
      </ul>
      {openAt !== null && <MomentViewer groups={groups} startAt={openAt} onSeen={markSeen} onClose={() => setOpenAt(null)} />}
    </section>
  );
}
