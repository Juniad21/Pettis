import CommunityNav from '@/components/communities/CommunityNav';

/** Every Communities page gets the "Communities / Messages" tabs. */
export default function CommunitiesLayout({ children }) {
  return (
    <>
      <CommunityNav />
      {children}
    </>
  );
}
