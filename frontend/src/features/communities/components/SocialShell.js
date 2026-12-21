// The frame around posts, communities and messages.
// Feature: Communities.
'use client';

import { Suspense } from 'react';
import { usePathname } from 'next/navigation';
import { SocialProvider } from '@/features/communities/hooks/SocialHub';
import SocialRail, { SocialStrip } from '@/features/communities/components/SocialRail';
import SocialSidebar from '@/features/communities/components/SocialSidebar';
import ChatDock from '@/features/messaging/components/ChatDock';

/**
 * Three columns on a wide screen (shortcuts, the page, people), two on a laptop, one on a phone. The Messages page has
 * its own list of chats, so it takes the place of the right column. Suspense: the shortcuts read the ?tab= part of the
 * address, and Next.js asks for a boundary around that.
 */
export default function SocialShell({ children }) {
  const onMessages = usePathname().startsWith('/communities/messages');
  return (
    <SocialProvider>
      <Suspense fallback={null}>
        <SocialStrip />
      </Suspense>
      <div
        className={`grid items-start gap-6 xl:grid-cols-[240px_minmax(0,1fr)] ${
          onMessages ? '' : '2xl:grid-cols-[260px_minmax(0,1fr)_340px]'
        }`}
      >
        <Suspense fallback={<div className="hidden xl:block" />}>
          <SocialRail />
        </Suspense>
        <div className="min-w-0">{children}</div>
        {!onMessages && <SocialSidebar />}
      </div>
      <ChatDock />
    </SocialProvider>
  );
}
