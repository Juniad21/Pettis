/** The small cross that closes or removes something. Always a full 44px target. `dark` is for dark backgrounds. */
export default function CloseButton({ label = 'Close', dark = false, className = '', ...rest }) {
  return (
    <button
      type="button"
      aria-label={label}
      className={`icon-btn rounded-full ${dark ? '!bg-white/15 !text-white hover:!bg-white/30' : ''} ${className}`}
      {...rest}
    >
      <svg viewBox="0 0 12 12" aria-hidden="true" className="h-3.5 w-3.5">
        <path d="M2 2l8 8M10 2l-8 8" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
      </svg>
    </button>
  );
}
