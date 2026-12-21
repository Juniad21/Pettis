// The "Missing" label.
// Feature: Lost and Found.
import Link from 'next/link';

/** Small red "MISSING" pill on the owner's pet card. Links to the pet's open missing report. */
export default function MissingBadge({ petId }) {
  return (
    <Link
      href={`/lost-found/pet/${petId}`}
      className="badge min-h-[44px] bg-danger-600 px-4 text-white hover:bg-danger-700"
      title="This pet has an open missing report"
    >
      Missing
    </Link>
  );
}
