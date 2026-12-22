import SocialShell from '@/features/communities/components/SocialShell';

/** Communities and messages share their chats, groups and the small chat window. */
export default function CommunitiesLayout({ children }) {
  return <SocialShell>{children}</SocialShell>;
}
