// Label for owner and moderator.
// Feature: Communities.
import { ROLE_META } from '@/features/communities/utils/communityFormat';

export default function RoleBadge({ role }) {
  if (!role) return null;
  const r = ROLE_META[role] || ROLE_META.MEMBER;
  return <span className={`badge ${r.className}`}>{r.label}</span>;
}
