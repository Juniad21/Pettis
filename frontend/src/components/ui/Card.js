import Link from 'next/link';

/** White rounded panel. With href the whole card is a link and lifts on hover. */
export default function Card({ href, className = '', padded = true, children, ...rest }) {
  const classes = `card block ${padded ? 'p-5' : ''} ${href ? 'card-link' : ''} ${className}`;
  return href ? (
    <Link href={href} className={classes} {...rest}>
      {children}
    </Link>
  ) : (
    <div className={classes} {...rest}>
      {children}
    </div>
  );
}
