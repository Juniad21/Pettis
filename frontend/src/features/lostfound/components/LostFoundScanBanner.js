// Tells a finder that the pet is missing.
// Feature: Lost and Found.
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import SafeImage from '@/components/ui/SafeImage';

/** Red "this pet is missing" panel on the public pet page. `status` comes from useFinder. */
export default function LostFoundScanBanner({ status, petName }) {
  if (!status?.missing) return null;
  const name = status.petName || petName || 'This pet';
  return (
    <section aria-labelledby="lf-missing-title" className="overflow-hidden rounded-3xl bg-danger-700 text-white shadow-card">
      <div className="flex flex-wrap items-center gap-4 p-5 sm:p-6">
        {status.petPhotoUrl && (
          <SafeImage
            src={status.petPhotoUrl}
            alt={`Photo of ${name}`}
            fallbackEmoji="paw"
            className="h-24 w-24 shrink-0 rounded-2xl ring-2 ring-white/60"
          />
        )}
        <div className="min-w-0 flex-1">
          <span className="badge bg-white text-danger-700">
            <Emoji name="siren" size={14} decorative />
            Missing pet
          </span>
          <h2 id="lf-missing-title" className="mt-2 break-words text-2xl font-extrabold leading-tight sm:text-3xl">
            {name} has been reported missing
          </h2>
          <p className="mt-1 text-base">
            {status.missingSince && (
              <>
                Missing since <DateTimeBadge value={status.missingSince} variant="text" />.{' '}
              </>
            )}
            {status.lastSeenLocationText && <>Last seen near {status.lastSeenLocationText}.</>}
          </p>
        </div>
      </div>
      {status.description && (
        <p className="whitespace-pre-line break-words bg-danger-800 px-5 py-3 text-base sm:px-6">{status.description}</p>
      )}
    </section>
  );
}
