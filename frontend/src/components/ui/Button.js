import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';

const VARIANTS = {
  primary: 'bg-brand-700 text-white hover:bg-brand-800',
  secondary: 'border-2 border-brand-200 bg-white text-brand-800 hover:border-brand-400 hover:bg-mint-50',
  accent: 'bg-accent-600 text-white hover:bg-accent-700',
  danger: 'bg-danger-600 text-white hover:bg-danger-700',
  info: 'bg-info-600 text-white hover:bg-info-700',
};

const SIZES = {
  sm: 'min-h-[44px] px-4 text-sm',
  md: 'min-h-[48px] px-5 text-base',
  lg: 'min-h-[56px] px-6 text-base sm:text-lg',
};

/**
 * The one button. Give it href to make it a link. `loading` shows a spinner and blocks a second click.
 *   <Button variant="accent" icon="siren" href="/sos/new">Ask for help</Button>
 */
export default function Button({
  variant = 'primary', size = 'lg', icon, loading = false, full = false, href, className = '', children, disabled, type = 'button', ...rest
}) {
  const classes = `inline-flex items-center justify-center gap-2.5 rounded-2xl font-bold shadow-sm transition duration-150 hover:-translate-y-0.5 hover:shadow-card active:translate-y-0 active:scale-[0.98] disabled:pointer-events-none disabled:opacity-60 ${
    VARIANTS[variant] || VARIANTS.primary
  } ${SIZES[size] || SIZES.lg} ${full ? 'w-full' : ''} ${className}`;
  const content = (
    <>
      {loading ? (
        <span aria-hidden="true" className="h-5 w-5 animate-spin rounded-full border-2 border-current border-t-transparent" />
      ) : (
        icon && <Emoji name={icon} size={22} decorative />
      )}
      <span>{children}</span>
    </>
  );
  if (href && !disabled && !loading) {
    const external = /^(https?:|tel:|sms:|mailto:)/.test(href);
    return external ? (
      <a href={href} className={classes} {...rest}>
        {content}
      </a>
    ) : (
      <Link href={href} className={classes} {...rest}>
        {content}
      </Link>
    );
  }
  return (
    <button type={type} className={classes} disabled={disabled || loading} aria-busy={loading || undefined} {...rest}>
      {content}
    </button>
  );
}
