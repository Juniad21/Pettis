// Small building blocks for the Module 3 pages (Tele-Vet and Adoption).

export function Stars({ value = 0, count, size = 'text-sm' }) {
  const rounded = Math.round(Number(value) || 0);
  return (
    <span className={`inline-flex items-center gap-1 ${size}`} aria-label={`Rated ${value || 0} out of 5`}>
      <span className="tracking-tight text-amber-500" aria-hidden="true">
        {'★'.repeat(rounded)}
        <span className="text-slate-300">{'★'.repeat(5 - rounded)}</span>
      </span>
      {count !== undefined && (
        <span className="text-xs text-slate-500">
          {count > 0 ? `${Number(value).toFixed(1)} (${count})` : 'No ratings yet'}
        </span>
      )}
    </span>
  );
}

export function StatusChip({ meta, value }) {
  const m = meta[value] || { label: value, chip: 'bg-slate-100 text-slate-600' };
  return <span className={`badge ${m.chip}`}>{m.label}</span>;
}

export function VerifiedBadge({ verified }) {
  return verified ? (
    <span className="badge bg-emerald-50 text-emerald-700">✓ Verified</span>
  ) : (
    <span className="badge bg-slate-100 text-slate-500">Unverified</span>
  );
}

export function FieldError({ errors, name }) {
  return errors?.[name] ? <p className="mt-1 text-[11px] text-red-600">{errors[name]}</p> : null;
}

export function ErrorBanner({ message, onRetry }) {
  if (!message) return null;
  return (
    <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
      <span>{message}</span>
      {onRetry && (
        <button type="button" onClick={onRetry} className="font-semibold underline">
          Try again
        </button>
      )}
    </div>
  );
}

export function EmptyState({ emoji = '🐾', title, children }) {
  return (
    <div className="card flex flex-col items-center px-6 py-12 text-center">
      <div className="text-4xl" aria-hidden="true">
        {emoji}
      </div>
      <h3 className="mt-3 text-lg font-bold text-slate-800">{title}</h3>
      {children && <div className="mt-1 max-w-md text-sm text-slate-500">{children}</div>}
    </div>
  );
}

export function Disclaimer({ children }) {
  return (
    <div className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
      <span aria-hidden="true">⚠️</span>
      <span>{children}</span>
    </div>
  );
}

export function Pager({ page, totalPages, onChange }) {
  if (!totalPages || totalPages <= 1) return null;
  return (
    <div className="flex items-center justify-center gap-3 pt-2 text-sm">
      <button type="button" className="btn-outline" disabled={page <= 0} onClick={() => onChange(page - 1)}>
        ← Previous
      </button>
      <span className="text-slate-500">
        Page {page + 1} of {totalPages}
      </span>
      <button
        type="button"
        className="btn-outline"
        disabled={page + 1 >= totalPages}
        onClick={() => onChange(page + 1)}
      >
        Next →
      </button>
    </div>
  );
}

export function ModuleHeader({ badge, title, subtitle, children }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-3">
      <div>
        <span className="badge bg-brand-50 text-brand-700">{badge}</span>
        <h1 className="mt-2 text-3xl font-extrabold text-slate-900">{title}</h1>
        {subtitle && <p className="text-sm text-slate-500">{subtitle}</p>}
      </div>
      {children && <div className="flex flex-wrap gap-2">{children}</div>}
    </div>
  );
}
