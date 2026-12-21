import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import PetBackdrop from '@/components/ui/PetBackdrop';

const TONES = {
  green: 'bg-mint-100',
  red: 'bg-danger-50',
  orange: 'bg-accent-50',
  blue: 'bg-info-50',
  amber: 'bg-sun-50',
};

/**
 * The top of every main page: what this is, one plain sentence about what to do, and one big button.
 * action: { label, href | onClick, icon, variant }. children: extra small links or badges under the button.
 */
export default function PageHeader({ icon = 'paw', title, subtitle, action, secondary, tone = 'green', pets, children }) {
  return (
    <header className={`relative mb-6 overflow-hidden rounded-3xl p-6 sm:p-8 ${TONES[tone] || TONES.green}`}>
      <PetBackdrop pets={pets} />
      <div className="relative max-w-2xl md:pr-24">
        <div className="flex items-center gap-4">
          <span className="flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl bg-white shadow-card">
            <Emoji name={icon} size={34} decorative />
          </span>
          <h1 className="text-3xl font-extrabold leading-tight text-brand-900 sm:text-4xl">{title}</h1>
        </div>
        {subtitle && <p className="mt-3 text-base text-slate-700 sm:text-lg">{subtitle}</p>}
        {(action || secondary) && (
          <div className="mt-5 flex flex-col gap-3 sm:flex-row sm:flex-wrap">
            {action && (
              <Button href={action.href} onClick={action.onClick} icon={action.icon} variant={action.variant || 'accent'}>
                {action.label}
              </Button>
            )}
            {secondary && (
              <Button href={secondary.href} onClick={secondary.onClick} icon={secondary.icon} variant="secondary">
                {secondary.label}
              </Button>
            )}
          </div>
        )}
        {children && <div className="mt-4">{children}</div>}
      </div>
    </header>
  );
}
