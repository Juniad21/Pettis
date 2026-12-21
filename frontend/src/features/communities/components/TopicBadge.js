// Label for the topic of a community.
// Feature: Communities.
import { topicMeta } from '@/features/communities/utils/communityFormat';
import Emoji from '@/components/ui/Emoji';

export default function TopicBadge({ topic }) {
  const t = topicMeta(topic);
  return (
    <span className={`badge gap-1 ${t.className}`}>
      <span aria-hidden><Emoji name={t.icon} decorative /></span>
      {t.label}
    </span>
  );
}
