// Ask for a foster home.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { api } from '@/lib/api';
import { ANIMAL_OPTIONS, numberOrNull } from '@/features/rescue/utils/rescueFormat';
import { ErrorBanner, ModuleHeader } from '@/components/ui/CareUi';
import Button from '@/components/ui/Button';
import Field from '@/components/ui/Field';
import OptionCards from '@/components/ui/OptionCards';
import WithTips from '@/components/ui/WithTips';

export default function NewFosterRequestPage() {
  const router = useRouter();
  const [cases, setCases] = useState([]);
  const [form, setForm] = useState({
    species: 'Dog',
    animalDescription: '',
    careNeeded: '',
    estimatedDays: '14',
    city: '',
    area: '',
    rescueCaseId: '',
  });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api('/api/rescue/cases/mine?size=50')
      .then((res) => !cancelled && setCases((res?.items || []).filter((c) => c.reportedByMe)))
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFieldErrors({});
    try {
      const created = await api('/api/foster/requests', {
        method: 'POST',
        body: {
          ...form,
          estimatedDays: numberOrNull(form.estimatedDays),
          rescueCaseId: numberOrNull(form.rescueCaseId),
        },
      });
      router.push(`/foster/${created.id}`);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <WithTips topic="foster">
      <ModuleHeader icon="house" tone="amber" title="Ask for a foster home" subtitle="Volunteers who can foster in your city are notified.">
        <Link href="/foster" className="btn-outline">
          ← Foster board
        </Link>
      </ModuleHeader>

      <form onSubmit={submit} className="card space-y-5 p-5 sm:p-6">
        <OptionCards
          legend="Which animal needs a home?"
          options={ANIMAL_OPTIONS}
          value={form.species}
          onChange={(species) => setForm((f) => ({ ...f, species }))}
          columns={5}
          error={fieldErrors.species}
        />
        <OptionCards
          legend="For how long?"
          options={[
            { value: '7', label: '1 week', icon: 'calendar' },
            { value: '14', label: '2 weeks', icon: 'calendar' },
            { value: '30', label: '1 month', icon: 'calendar' },
            { value: '60', label: '2 months', icon: 'calendar' },
          ]}
          value={String(form.estimatedDays)}
          onChange={(estimatedDays) => setForm((f) => ({ ...f, estimatedDays }))}
          columns={4}
          compact
        />
        <Field label="Or type the number of days" required error={fieldErrors.estimatedDays}>
          <input className="input" type="number" min={1} max={180} value={form.estimatedDays} onChange={set('estimatedDays')} />
        </Field>
        <Field label="About the animal" required error={fieldErrors.animalDescription}>
          <textarea className="input" rows={3} value={form.animalDescription} onChange={set('animalDescription')} minLength={10} maxLength={500} placeholder="Age, temperament, health, how it was found..." />
        </Field>
        <Field label="Care needed" hint="Optional" error={fieldErrors.careNeeded}>
          <textarea className="input" rows={2} value={form.careNeeded} onChange={set('careNeeded')} maxLength={400} placeholder="Medicine twice a day, a quiet room..." />
        </Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="City" required error={fieldErrors.city}>
            <input className="input" value={form.city} onChange={set('city')} maxLength={80} placeholder="Dhaka" />
          </Field>
          <Field label="Area" hint="Optional" error={fieldErrors.area}>
            <input className="input" value={form.area} onChange={set('area')} maxLength={80} placeholder="Mirpur" />
          </Field>
        </div>
        {cases.length > 0 && (
          <Field label="Linked rescue case" hint="Optional" error={fieldErrors.rescueCaseId}>
            <select className="input" value={form.rescueCaseId} onChange={set('rescueCaseId')}>
              <option value="">None</option>
              {cases.map((c) => (
                <option key={c.id} value={c.id}>
                  #{c.id} · {c.species} · {c.address}
                </option>
              ))}
            </select>
          </Field>
        )}
        <ErrorBanner message={error} />
        <Button type="submit" variant="accent" icon="house" full loading={saving}>
          Ask for a foster home
        </Button>
      </form>
    </WithTips>
  );
}
