import Link from 'next/link';

/** Small red "MISSING" pill on the owner's pet card. Links to the pet's open missing report. */
export default function MissingBadge({ petId }) {
  return (
    <Link
      href={`/lost-found/pet/${petId}`}
      className="badge bg-red-600 text-white hover:bg-red-700"
      title="This pet has an open missing report"
    >
      Missing
    </Link>
  );
}
