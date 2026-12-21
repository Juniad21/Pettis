// Frame around the login and register forms.
// Feature: Accounts and login.
import Logo from '@/components/Logo';
import Emoji from '@/components/ui/Emoji';
import PetBackdrop from '@/components/ui/PetBackdrop';
import ThemeSwitch from '@/components/ui/ThemeSwitch';

const REASONS = [
  ['camera', 'A QR tag for every pet'],
  ['siren', 'Help from people near you'],
  ['stethoscope', 'Vets you can chat with'],
];

/** The frame of the login and register pages: a welcome panel with pets on big screens, the form next to it. */
export default function AuthShell({ title, subtitle, children, footer, wide = false }) {
  return (
    <main className="grid min-h-screen bg-canvas lg:grid-cols-[minmax(0,1fr)_minmax(0,1.1fr)]">
      <section className="relative hidden flex-col justify-between overflow-hidden bg-brand-800 p-12 text-white lg:flex" aria-label="About Pettis">
        <PetBackdrop dark pets={['dog', 'cat', 'rabbit', 'bird']} />
        <div className="relative">
          <Logo light />
        </div>
        <div className="relative max-w-lg">
          <p className="text-5xl font-extrabold leading-tight">Every pet deserves a way home.</p>
          <p className="mt-5 text-xl">Care, safety and friends for your pet, all in one place.</p>
          <ul className="mt-8 space-y-3">
            {REASONS.map(([icon, text]) => (
              <li key={icon} className="flex items-center gap-4 text-lg font-semibold">
                <span className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white">
                  <Emoji name={icon} size={28} decorative />
                </span>
                {text}
              </li>
            ))}
          </ul>
        </div>
        <p className="relative text-sm">CSE471, Group 4, Pettis</p>
      </section>

      <section className="relative flex items-center justify-center overflow-hidden p-4 sm:p-8">
        <PetBackdrop pets={['cat', 'dog']} />
        <ThemeSwitch className="!absolute right-4 top-4 z-10" />
        <div className={`card relative w-full p-6 sm:p-8 ${wide ? 'max-w-2xl' : 'max-w-md'}`}>
          <div className="mb-6 lg:hidden">
            <Logo />
          </div>
          <h1 className="text-3xl font-extrabold text-brand-900">{title}</h1>
          <p className="mb-6 mt-1 text-base text-slate-600">{subtitle}</p>
          {children}
          <div className="mt-6 text-center text-base text-slate-700">{footer}</div>
        </div>
      </section>
    </main>
  );
}
