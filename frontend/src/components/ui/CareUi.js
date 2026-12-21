// Small parts used by many pages: sections, errors, paging and stars.
// Feature: Shared building blocks.
// Small building blocks shared by most pages: the page header, error and info boxes, pager, stars and badges.

import Emoji from '@/components/ui/Emoji';
import PageHeader from '@/components/ui/PageHeader';
import BaseEmptyState from '@/components/ui/EmptyState';

export function Stars({ value = 0, count, size = 'text-sm' }) {
  const rounded = Math.round(Number(value) || 0);
  return (
    <span className={`inline-flex items-center gap-1.5 ${size}`}>
      <span className="inline-flex gap-0.5" role="img" aria-label={`Rated ${value || 0} out of 5`}>
        {[1, 2, 3, 4, 5].map((n) => (
          <Emoji key={n} name="star" size="1.1em" decorative className={n <= rounded ? '' : 'opacity-25 grayscale'} />
        ))}
      </span>
      {count !== undefined && (
        <span className="text-sm text-slate-600">
          {count > 0 ? `${Number(value).toFixed(1)} (${count})` : 'No ratings yet'}
        </span>
      )}
    </span>
  );
}

export function StatusChip({ meta, value }) {
  const m = meta[value] || { label: value, chip: 'bg-slate-100 text-slate-700' };
  return <span className={`badge ${m.chip}`}>{m.label}</span>;
}

export function VerifiedBadge({ verified }) {
  return verified ? (
    <span className="badge bg-mint-100 text-brand-800">
      <Emoji name="check" size={14} decorative />
      Verified
    </span>
  ) : (
    <span className="badge bg-slate-100 text-slate-700">Not verified</span>
  );
}

export function FieldError({ errors, name }) {
  return errors?.[name] ? <p className="field-error">{errors[name]}</p> : null;
}

export function ErrorBanner({ message, onRetry }) {
  if (!message) return null;
  return (
    <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-danger-50 px-4 py-3 font-medium text-danger-700">
      <span className="flex items-center gap-2">
        <Emoji name="warning" size={20} decorative />
        {message}
      </span>
      {onRetry && (
        <button type="button" onClick={onRetry} className="btn-outline !border-danger-100 !text-danger-700">
          Try again
        </button>
      )}
    </div>
  );
}

/** Empty list message. `emoji` is an Emoji name; action: { label, href | onClick, icon }. */
export function EmptyState({ emoji = 'paw', title, children, action }) {
  return (
    <BaseEmptyState
      icon={emoji}
      title={title}
      actionLabel={action?.label}
      actionHref={action?.href}
      onAction={action?.onClick}
      actionIcon={action?.icon}
    >
      {children}
    </BaseEmptyState>
  );
}

const NOTICE = {
  amber: 'bg-sun-50 text-sun-700 ring-sun-200',
  green: 'bg-mint-100 text-brand-900 ring-mint-300',
  blue: 'bg-info-50 text-info-700 ring-info-100',
  red: 'bg-danger-50 text-danger-700 ring-danger-100',
};

/** A short message the reader should notice: tone amber (warning), green (good), blue (info) or red (problem). */
export function Notice({ icon = 'idea', tone = 'blue', className = '', children }) {
  return (
    <div className={`flex items-start gap-3 rounded-2xl px-4 py-3 text-base font-medium ring-1 ${NOTICE[tone] || NOTICE.blue} ${className}`}>
      <Emoji name={icon} size={24} decorative className="shrink-0" />
      <div className="min-w-0">{children}</div>
    </div>
  );
}

export function Disclaimer({ children }) {
  return (
    <Notice icon="warning" tone="amber">
      {children}
    </Notice>
  );
}

export function Pager({ page, totalPages, onChange }) {
  if (!totalPages || totalPages <= 1) return null;
  return (
    <nav aria-label="Pages" className="flex items-center justify-center gap-3 pt-2 text-base">
      <button type="button" className="btn-outline" disabled={page <= 0} onClick={() => onChange(page - 1)}>
        Previous
      </button>
      <span className="text-slate-700" aria-live="polite">
        Page {page + 1} of {totalPages}
      </span>
      <button type="button" className="btn-outline" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
        Next
      </button>
    </nav>
  );
}

/** Page header for the module pages. children: the buttons (links with the btn classes). */
export function ModuleHeader({ icon, title, subtitle, tone, pets, children }) {
  return (
    <PageHeader icon={icon} title={title} subtitle={subtitle} tone={tone} pets={pets}>
      {children && <div className="header-actions flex flex-wrap items-center gap-3">{children}</div>}
    </PageHeader>
  );
}
