import Link from 'next/link';

/** "Report missing" link that opens the new-report form with MISSING selected and this pet picked. */
export default function ReportPetLink({ petId }) {
  return (
    <Link
      href={`/lost-found/new?type=MISSING&petId=${petId}`}
      className="badge bg-white text-red-700 ring-1 ring-red-200 hover:bg-red-50"
    >
      Report missing
    </Link>
  );
}
