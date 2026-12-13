import { ASSISTANCE_META } from '@/lib/sosFormat';

/** The general first-aid tip from the API, with a clear "not a diagnosis" note. */
export default function FirstAidTip({ tip, type }) {
  if (!tip) return null;
  const prefix = 'General guidance only, not a diagnosis. ';
  const body = tip.startsWith(prefix) ? tip.slice(prefix.length) : tip;
  return (
    <section aria-labelledby="sos-tip-title" className="rounded-2xl border border-amber-200 bg-sun-50 p-4">
      <h2 id="sos-tip-title" className="flex items-center gap-2 text-sm font-extrabold text-slate-900">
        <span aria-hidden>⛑️</span> First-aid tip{type ? `: ${ASSISTANCE_META[type]?.label || ''}` : ''}
      </h2>
      <p className="mt-1 text-sm leading-relaxed text-slate-700">{body}</p>
      <p className="mt-2 text-[11px] font-semibold text-sun-600">
        General guidance only, not a diagnosis. Always contact a vet.
      </p>
    </section>
  );
}
