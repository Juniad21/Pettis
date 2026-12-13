import { initial } from '@/lib/postFormat';

const COLORS = [
  'bg-brand-100 text-brand-800',
  'bg-amber-100 text-amber-800',
  'bg-sky-100 text-sky-800',
  'bg-rose-100 text-rose-800',
  'bg-violet-100 text-violet-800',
  'bg-cyan-100 text-cyan-800',
];

/** The author's initial in a coloured circle (stable colour per user id). Display names only, no photos. */
export default function AuthorAvatar({ author, size = 'md' }) {
  const color = author ? COLORS[Math.abs(Number(author.id) || 0) % COLORS.length] : 'bg-slate-100 text-slate-400';
  const dims = size === 'sm' ? 'h-8 w-8 text-xs' : 'h-10 w-10 text-sm';
  return (
    <span aria-hidden className={`flex shrink-0 items-center justify-center rounded-full font-bold ${dims} ${color}`}>
      {author ? initial(author.displayName) : '–'}
    </span>
  );
}
