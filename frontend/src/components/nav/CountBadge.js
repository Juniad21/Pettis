/** The small red number next to Messages and other pages with something new. */
export default function CountBadge({ count }) {
  if (!count) return null;
  return (
    <span
      className="inline-flex h-5 min-w-[1.25rem] items-center justify-center rounded-full bg-danger-600 px-1 text-xs font-bold text-white"
      aria-label={`${count} new`}
    >
      {count > 99 ? '99+' : count}
    </span>
  );
}
