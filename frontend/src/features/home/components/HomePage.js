// The first page after logging in: a welcome and one card for every feature.
// Feature: Welcome page.
'use client';

import Link from 'next/link';
import { menuFor } from '@/components/nav/menuConfig';
import Emoji from '@/components/ui/Emoji';
import { TILE_COLORS, TILE_PETS } from '@/components/ui/FeatureTiles';
import PageHeader from '@/components/ui/PageHeader';
import { useAuth } from '@/lib/AuthContext';

/** The coloured part opens the feature. The small links below open one of its pages straight away. */
function FeatureCard({ feature, pet }) {
  return (
    <li className="card card-link flex flex-col overflow-hidden">
      <Link
        href={feature.pages[0].href}
        className={`group relative flex min-h-[132px] flex-1 items-center gap-4 overflow-hidden p-5 text-white focus-visible:ring-inset focus-visible:ring-offset-0 ${TILE_COLORS[feature.color]}`}
      >
        <span aria-hidden="true" className="absolute -bottom-5 -right-4 opacity-30 transition duration-300 group-hover:-translate-y-2 group-hover:opacity-60">
          <Emoji name={pet} size={110} decorative />
        </span>
        <span className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-white">
          <Emoji name={feature.icon} size={36} decorative />
        </span>
        <span className="relative min-w-0">
          <span className="block text-xl font-extrabold leading-tight">{feature.label}</span>
          <span className="mt-1 block text-sm">{feature.description}</span>
        </span>
      </Link>
      {feature.pages.length > 1 && (
        <ul className="flex flex-wrap gap-x-1 px-3 py-1.5">
          {feature.pages.map((page) => (
            <li key={page.href}>
              <Link href={page.href} className="text-btn">
                <Emoji name={page.icon} size={18} decorative /> {page.label}
              </Link>
            </li>
          ))}
        </ul>
      )}
    </li>
  );
}

export default function HomePage() {
  const { user } = useAuth();
  return (
    <>
      <PageHeader
        icon="paw"
        title="Welcome to Pettis"
        subtitle={`Hi ${user.fullName.split(' ')[0]}! Everything for your pet is in one place. Pick a card to start.`}
        pets={['dog', 'cat', 'rabbit', 'bird']}
      />
      <h2 className="section-title mb-4">What do you want to do?</h2>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
        {menuFor(user).map((feature, i) => (
          <FeatureCard key={feature.id} feature={feature} pet={TILE_PETS[i % TILE_PETS.length]} />
        ))}
      </ul>
    </>
  );
}
