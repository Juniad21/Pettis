// Loading circle for a page or a small area.
// Feature: Shared building blocks.
import PageSkeleton from '@/components/ui/Skeleton';

/** Loading state. `full` covers the whole screen (before we know who is logged in); otherwise a page skeleton. */
export default function Spinner({ full = false }) {
  if (!full) return <PageSkeleton />;
  return (
    <div role="status" className="min-h-screen px-4 py-6 lg:pl-32 lg:pr-6">
      <PageSkeleton cards={4} tiles />
    </div>
  );
}
