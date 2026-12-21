// Round pet photo with a species picture as fallback.
// Feature: Shared building blocks.
import SafeImage from '@/components/ui/SafeImage';
import { speciesEmoji } from '@/lib/media';

/** Round pet photo, or the animal's emoji when there is no photo (or it cannot be loaded). */
export default function PetAvatar({ photoUrl, species, name, size = 'h-20 w-20' }) {
  return (
    <SafeImage
      src={photoUrl}
      alt={name || 'Pet photo'}
      fallbackEmoji={speciesEmoji(species)}
      className={`${size} shrink-0 rounded-full ring-4 ring-white`}
    />
  );
}
