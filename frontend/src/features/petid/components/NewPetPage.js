// Add a pet.
// Feature: Smart Pet ID and scan alerts.
// FLOW: PetForm without `initial` -> POST /api/pets -> back to the dashboard.
'use client';

import { useRouter } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import PetForm from '@/features/petid/components/PetForm';

export default function NewPetPage() {
  const router = useRouter();
  const { user } = useAuth();

  return (
    <div className="space-y-4">
      <PetForm defaultOwnerName={user?.fullName} onSaved={() => router.push('/dashboard')} />
    </div>
  );
}
