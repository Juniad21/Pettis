// Add a pet.
// Feature: Smart Pet ID and scan alerts.
'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import PetForm from '@/features/petid/components/PetForm';

export default function NewPetPage() {
  const router = useRouter();
  const { user } = useAuth();

  return (
    <div className="space-y-4">
      <Link href="/dashboard" className="back-link">
        ← Back to My Pet IDs
      </Link>
      <PetForm defaultOwnerName={user?.fullName} onSaved={() => router.push('/dashboard')} />
    </div>
  );
}
