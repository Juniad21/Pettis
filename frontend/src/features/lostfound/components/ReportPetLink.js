// Link to report one of the owner's pets as lost.
// Feature: Lost and Found.
import Link from 'next/link';

/** "Report missing" link that opens the new-report form with MISSING selected and this pet picked. */
export default function ReportPetLink({ petId }) {
  return (
    <Link
      href={`/lost-found/new?type=MISSING&petId=${petId}`}
      className="badge min-h-[44px] bg-white px-4 text-danger-700 ring-1 ring-danger-200 hover:bg-danger-50"
    >
      Report missing
    </Link>
  );
}
