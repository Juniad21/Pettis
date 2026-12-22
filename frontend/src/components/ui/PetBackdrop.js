import Emoji from '@/components/ui/Emoji';

export const PAWS = `url("data:image/svg+xml,${encodeURIComponent(
  "<svg xmlns='http://www.w3.org/2000/svg' width='120' height='120' viewBox='0 0 120 120'><g fill='#1f6b45'>" +
    "<g transform='translate(24 22) rotate(-18)'><ellipse cx='0' cy='10' rx='9' ry='7'/><circle cx='-10' cy='-1' r='4'/><circle cx='-3.5' cy='-7' r='4'/><circle cx='3.5' cy='-7' r='4'/><circle cx='10' cy='-1' r='4'/></g>" +
    "<g transform='translate(86 82) rotate(24)'><ellipse cx='0' cy='10' rx='9' ry='7'/><circle cx='-10' cy='-1' r='4'/><circle cx='-3.5' cy='-7' r='4'/><circle cx='3.5' cy='-7' r='4'/><circle cx='10' cy='-1' r='4'/></g></g></svg>"
)}")`;

/**
 * Decoration only: soft paw prints and pets peeking over the edges. The parent needs "relative overflow-hidden", and
 * the text on top needs "relative". Hidden from screen readers, never catches clicks, no pets on small screens.
 */
export default function PetBackdrop({ pets = ['dog', 'cat'], dark = false }) {
  const spots = ['-bottom-5 right-8 rotate-6', '-bottom-6 right-32 -rotate-6', '-top-5 right-1/4 rotate-180', '-bottom-5 right-56 rotate-3'];
  return (
    <div aria-hidden="true" className="pointer-events-none absolute inset-0 overflow-hidden">
      <div className={`absolute inset-0 ${dark ? 'opacity-[0.14] invert' : 'opacity-[0.06] dark:opacity-20'}`} style={{ backgroundImage: PAWS }} />
      {pets.slice(0, spots.length).map((name, i) => (
        <span key={`${name}-${i}`} className={`absolute hidden opacity-90 md:block ${spots[i]}`}>
          <Emoji name={name} size={i === 0 ? 84 : 64} decorative />
        </span>
      ))}
    </div>
  );
}
