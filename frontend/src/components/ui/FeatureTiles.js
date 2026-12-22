import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';

// Each colour is used for one feature in a row, so people learn "the red one is SOS"
export const TILE_COLORS = {
  green: 'bg-brand-700 hover:bg-brand-800',
  orange: 'bg-accent-600 hover:bg-accent-700',
  red: 'bg-danger-600 hover:bg-danger-700',
  blue: 'bg-info-600 hover:bg-info-700',
  purple: 'bg-violet-700 hover:bg-violet-800',
  pink: 'bg-pink-700 hover:bg-pink-800',
  teal: 'bg-teal-700 hover:bg-teal-800',
  amber: 'bg-sun-600 hover:bg-sun-700',
};

// The pet that looks out of each tile
export const TILE_PETS = ['dog', 'cat', 'rabbit', 'parrot', 'hamster', 'turtle', 'poodle', 'tropical-fish'];

/** "What do you want to do?" Big coloured tiles. tiles: [{ href | onClick, icon, title, text, color }] */
export default function FeatureTiles({ title = 'What do you want to do?', tiles }) {
  return (
    <section className="mb-8" aria-label={title}>
      <h2 className="section-title mb-3">{title}</h2>
      <div className={`grid gap-3 xs:grid-cols-2 ${tiles.length > 2 ? 'lg:grid-cols-4' : ''}`}>
        {tiles.map((tile, i) => {
          const classes = `group relative flex min-h-[112px] w-full items-center gap-4 overflow-hidden rounded-2xl p-5 text-left text-white shadow-card transition duration-200 hover:-translate-y-1 hover:shadow-lift ${
            TILE_COLORS[tile.color] || TILE_COLORS.green
          }`;
          const content = (
            <>
              <span aria-hidden="true" className="absolute -bottom-4 -right-3 opacity-30 transition duration-300 group-hover:-translate-y-1 group-hover:opacity-50">
                <Emoji name={TILE_PETS[i % TILE_PETS.length]} size={88} decorative />
              </span>
              <span className="relative flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl bg-white">
                <Emoji name={tile.icon} size={32} decorative />
              </span>
              <span className="relative min-w-0">
                <span className="block text-lg font-extrabold leading-tight">{tile.title}</span>
                <span className="mt-0.5 block text-sm text-white">{tile.text}</span>
              </span>
            </>
          );
          return tile.href ? (
            <Link key={tile.title} href={tile.href} className={classes}>
              {content}
            </Link>
          ) : (
            <button key={tile.title} type="button" onClick={tile.onClick} className={classes}>
              {content}
            </button>
          );
        })}
      </div>
    </section>
  );
}
