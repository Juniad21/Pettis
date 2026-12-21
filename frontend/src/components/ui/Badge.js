import Emoji from '@/components/ui/Emoji';

const TONES = {
  green: 'bg-brand-100 text-brand-800',
  orange: 'bg-accent-100 text-accent-700',
  red: 'bg-danger-100 text-danger-700',
  blue: 'bg-info-100 text-info-700',
  amber: 'bg-sun-100 text-sun-700',
  grey: 'bg-slate-100 text-slate-700',
};

/** A small status label. Always says it in words too, never by colour alone. */
export default function Badge({ tone = 'green', icon, className = '', children }) {
  return (
    <span className={`badge ${TONES[tone] || TONES.green} ${className}`}>
      {icon && <Emoji name={icon} size={14} decorative />}
      {children}
    </span>
  );
}
