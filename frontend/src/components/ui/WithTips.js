import Link from 'next/link';
import Emoji from '@/components/ui/Emoji';

const TIPS = {
  adoption: {
    icon: 'home',
    pet: 'dog-full',
    title: 'A good listing',
    tips: ['Use a clear photo in daylight.', 'Be honest about health and habits.', 'Meet new families in a public place first.'],
    links: [['/education', 'Read care guides'], ['/adoption/mine', 'See my listings']],
  },
  blood: {
    icon: 'drop-of-blood',
    pet: 'dog',
    title: 'While you wait',
    tips: ['Call your vet first: they may have blood ready.', 'Write the exact clinic, so donors can find it.', 'Keep your phone close and the sound on.'],
    links: [['/blood', 'Search donors'], ['/nearby', 'Find the nearest clinic']],
  },
  foster: {
    icon: 'house',
    pet: 'cat-full',
    title: 'About fostering',
    tips: ['Say how long the pet needs a home.', 'Tell people about medicine and food.', 'Agree who pays for the vet.'],
    links: [['/foster', 'See all foster requests'], ['/adoption', 'Pets for adoption']],
  },
  sos: {
    icon: 'siren',
    pet: 'guide-dog',
    title: 'While help is coming',
    tips: ['Call a vet if you can.', 'Keep yourself safe: a hurt pet may bite.', 'Keep the pet warm, quiet and still.'],
    links: [['/nearby', 'Nearest vet on the map'], ['/blood', 'Find a blood donor']],
  },
  play: {
    icon: 'trophy',
    pet: 'cat',
    title: 'More to play',
    tips: ['Come back every day to keep your streak.', 'Care challenges earn points too.'],
    links: [['/play/trivia', 'Pet quiz'], ['/play/memory', 'Memory game'], ['/play/challenges', 'Care challenges']],
  },
  rescue: {
    icon: 'camera',
    pet: 'dog-full',
    title: 'When you find a pet',
    tips: ['Look for a tag on the collar.', 'Move slowly and speak softly.', 'Call the owner before you move the pet.'],
    links: [['/volunteer/cases', 'Open cases'], ['/blood/board', 'Blood requests']],
  },
};

/** A form or a game, with helpful tips next to it, so a wide screen is not left empty. */
export default function WithTips({ topic, className = 'space-y-6', children }) {
  const { icon, pet, title, tips, links } = TIPS[topic];
  return (
    <div className="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_340px] 2xl:grid-cols-[minmax(0,1fr)_420px]">
      <div className={`min-w-0 ${className}`}>{children}</div>
      <aside aria-label={title} className="relative overflow-hidden rounded-3xl bg-mint-100 p-6 xl:sticky xl:top-20">
        <span aria-hidden="true" className="absolute -bottom-8 -right-6 opacity-25">
          <Emoji name={pet} size={190} decorative />
        </span>
        <div className="relative">
          <h2 className="section-title flex items-center gap-3">
            <Emoji name={icon} size={30} decorative /> {title}
          </h2>
          <ul className="mt-4 space-y-3">
            {tips.map((tip) => (
              <li key={tip} className="flex gap-3 text-base text-slate-700">
                <Emoji name="paw" size={20} decorative className="mt-1" /> {tip}
              </li>
            ))}
          </ul>
          <div className="mt-5 flex flex-col items-start gap-2">
            {links.map(([href, label]) => (
              <Link key={href} href={href} className="btn-outline">
                {label}
              </Link>
            ))}
          </div>
        </div>
      </aside>
    </div>
  );
}
