'use client';

import { usePathname } from 'next/navigation';
import Emoji from '@/components/ui/Emoji';
import { PAWS } from '@/components/ui/PetBackdrop';

// Which pictures fit which part of the app. The first part of the address decides.
const SCENES = {
  home: ['dog', 'cat', 'rabbit', 'bird', 'hamster', 'turtle'],
  help: ['guide-dog', 'cat-full', 'ambulance', 'dog-full', 'helmet', 'lifebuoy'],
  social: ['cat', 'poodle', 'parrot', 'dog', 'rabbit-full', 'tropical-fish'],
  shop: ['dog', 'cat', 'bone', 'fish', 'carrot', 'teddy'],
  play: ['dog', 'cat', 'ball', 'yarn', 'hamster', 'trophy'],
};
const SECTION = {
  sos: 'help', blood: 'help', rescue: 'help', foster: 'help', volunteer: 'help', 'lost-found': 'help',
  posts: 'social', communities: 'social', adoption: 'social', notifications: 'social',
  marketplace: 'shop', cart: 'shop', orders: 'shop', refills: 'shop',
  play: 'play', 'ai-studio': 'play',
};

// Place, size and start of the slow movement. The edges are used most, because cards cover the middle.
const SPOTS = [
  { at: '-right-10 top-24', size: 300, delay: '0s' },
  { at: '-left-12 bottom-10', size: 320, delay: '-4s' },
  { at: '-bottom-16 right-[30%]', size: 240, delay: '-7s' },
  { at: 'left-[24%] top-[18%]', size: 170, delay: '-2s' },
  { at: 'bottom-[16%] right-[6%]', size: 190, delay: '-10s' },
  { at: 'left-[48%] top-[46%]', size: 150, delay: '-12s' },
];

/**
 * Decoration behind every page: soft colours, paw prints and large faded pets. It stays still while the page scrolls,
 * sits under everything, never catches clicks and is hidden from screen readers.
 */
export default function PetScene() {
  const section = (usePathname() || '').split('/')[1];
  const pets = SCENES[SECTION[section] || 'home'];
  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
      <div className="pet-glow absolute inset-0" />
      <div className="absolute inset-0 opacity-[0.05] dark:opacity-[0.1]" style={{ backgroundImage: PAWS }} />
      {SPOTS.map((spot, i) => (
        <span
          key={spot.at}
          className={`absolute animate-drift opacity-[0.14] dark:opacity-[0.17] ${i > 2 ? 'hidden lg:block' : ''} ${spot.at}`}
          style={{ animationDelay: spot.delay }}
        >
          <Emoji name={pets[i]} size={spot.size} decorative />
        </span>
      ))}
    </div>
  );
}
