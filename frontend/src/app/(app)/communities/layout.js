import SocialShell from '@/features/communities/components/SocialShell';

/** Communities and messages are part of the social space, together with Pet Posts. */
export default function CommunitiesLayout({ children }) {
  return <SocialShell>{children}</SocialShell>;
}
