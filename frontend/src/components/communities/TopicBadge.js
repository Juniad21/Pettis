import { topicMeta } from '@/lib/communityFormat';

export default function TopicBadge({ topic }) {
  const t = topicMeta(topic);
  return (
    <span className={`badge gap-1 ${t.className}`}>
      <span aria-hidden>{t.icon}</span>
      {t.label}
    </span>
  );
}
