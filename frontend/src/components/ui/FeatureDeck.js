import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';
import { TILE_COLORS, TILE_PETS } from '@/components/ui/FeatureTiles';
import SlideDeck from '@/components/ui/SlideDeck';

/** Tall picture cards in a slide deck. Each one opens another part of Pettis. Takes the same tiles as FeatureTiles. */
export default function FeatureDeck({ title = 'What do you want to do?', tiles }) {
  return (
    <SlideDeck title={title} slideClass="w-[78vw] max-w-[19rem]">
      {tiles.map((tile, i) => (
        <Link
          key={tile.href}
          href={tile.href}
          className={`group relative flex h-56 flex-col justify-between overflow-hidden rounded-3xl p-5 text-white shadow-card transition hover:shadow-lift ${
            TILE_COLORS[tile.color] || TILE_COLORS.green
          }`}
        >
          <span
            aria-hidden="true"
            className="absolute -bottom-6 -right-5 opacity-40 transition duration-300 group-hover:-translate-y-2 group-hover:opacity-60"
          >
            <Emoji name={TILE_PETS[i % TILE_PETS.length]} size={150} decorative />
          </span>
          <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-white">
            <Emoji name={tile.icon} size={32} decorative />
          </span>
          <span className="relative">
            <span className="block text-2xl font-extrabold leading-tight">{tile.title}</span>
            <span className="mt-1 block max-w-[12rem] text-base">{tile.text}</span>
          </span>
        </Link>
      ))}
    </SlideDeck>
  );
}
