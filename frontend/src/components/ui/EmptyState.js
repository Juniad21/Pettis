import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';

/** Shown instead of an empty list: what would be here, and one big button to start. */
export default function EmptyState({ icon = 'paw', title, children, actionLabel, actionHref, onAction, actionIcon, variant = 'accent' }) {
  return (
    <div className="card flex flex-col items-center gap-3 px-6 py-12 text-center">
      <span className="flex h-20 w-20 items-center justify-center rounded-full bg-mint-100">
        <Emoji name={icon} size={44} decorative />
      </span>
      <h3 className="text-xl font-extrabold text-brand-900">{title}</h3>
      {children && <div className="max-w-md text-base text-slate-600">{children}</div>}
      {actionLabel && (
        <Button href={actionHref} onClick={onAction} icon={actionIcon} variant={variant} className="mt-2">
          {actionLabel}
        </Button>
      )}
    </div>
  );
}
