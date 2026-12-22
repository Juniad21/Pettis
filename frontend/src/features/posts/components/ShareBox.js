// The "share something" box on top of the feed.
// Feature: Pet Posts.
'use client';

import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';
import AuthorAvatar from '@/features/posts/components/AuthorAvatar';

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
        <Link href="/posts/new" className="btn-outline">
          <Emoji name="camera" size={20} decorative /> <span className="hidden sm:inline">Photo or video</span>
          <span className="sr-only sm:hidden">Add a photo or video</span>
        </Link>
      </div>
    </section>
  );
}
