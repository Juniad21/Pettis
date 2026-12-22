import Emoji from '@/components/ui/Emoji';

export default function Logo({ light = false }) {
  return (
    <span className="inline-flex items-center gap-2">
      <span className={`flex h-10 w-10 items-center justify-center rounded-2xl ${light ? 'bg-white/15' : 'bg-mint-100'}`}>
        <Emoji name="paw" size={22} decorative />
      </span>
      <span className="leading-tight">
        <span className={`block text-lg font-extrabold ${light ? 'text-white' : 'text-brand-900'}`}>Pettis</span>
        <span className={`block text-xs ${light ? 'text-brand-100' : 'text-slate-600'}`}>All-in-One Pet Care</span>
      </span>
    </span>
  );
}
