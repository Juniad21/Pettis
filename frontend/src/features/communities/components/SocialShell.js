// The frame around communities and messages.
// Feature: Communities.
'use client';

import { usePathname } from 'next/navigation';
import { SocialProvider } from '@/features/communities/hooks/SocialHub';
import SocialSidebar from '@/features/communities/components/SocialSidebar';
import ChatDock from '@/features/messaging/components/ChatDock';

/**
 * The page, and on a very wide screen your chats and groups next to it. The Messages page has its own list of chats,
 * so it gets the full width. The pages of this feature are its tabs (nav/menuConfig.js).
 */
export default function SocialShell({ children }) {
  const onMessages = usePathname().startsWith('/communities/messages');
  return (
    <SocialProvider>
      <div className={`grid items-start gap-6 ${onMessages ? '' : '2xl:grid-cols-[minmax(0,1fr)_340px]'}`}>
        <div className="min-w-0">{children}</div>
        {!onMessages && <SocialSidebar />}
      </div>
      <ChatDock />
    </SocialProvider>
  );
}
