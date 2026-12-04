export default function Logo({ light = false }) {
  return (
    <span className="inline-flex items-center gap-2">
      <span className="flex h-8 w-8 items-center justify-center rounded-full bg-brand-100 text-base">🐾</span>
      <span className="leading-tight">
        <span className={`block text-base font-extrabold ${light ? 'text-white' : 'text-brand-900'}`}>Pettis</span>
        <span className={`block text-[10px] ${light ? 'text-brand-100' : 'text-slate-500'}`}>
          All-in-One Pet Care
        </span>
      </span>
    </span>
  );
}
