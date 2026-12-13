import { initials } from '@/lib/communityFormat';

const COLORS = [
  'bg-brand-100 text-brand-800',
  'bg-amber-100 text-amber-800',
  'bg-sky-100 text-sky-800',
  'bg-rose-100 text-rose-800',
  'bg-violet-100 text-violet-800',
  'bg-cyan-100 text-cyan-800',
];

/** Initials in a coloured circle (the colour is stable per user id). Display names only, no photos. */
export default function UserAvatar({ user, size = 'md' }) {
  const color = COLORS[Math.abs(Number(user?.id) || 0) % COLORS.length];
  const dims = size === 'sm' ? 'h-8 w-8 text-xs' : size === 'lg' ? 'h-12 w-12 text-base' : 'h-10 w-10 text-sm';
  return (
    <span aria-hidden className={`flex shrink-0 items-center justify-center rounded-full font-bold ${dims} ${color}`}>
      {user ? initials(user.displayName) : '–'}
    </span>
  );
}
