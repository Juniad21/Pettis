// All health entries of a pet.
// Feature: Health Records.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import PageHeader from '@/components/ui/PageHeader';
import Tabs from '@/components/ui/Tabs';
import { useAuth } from '@/lib/AuthContext';
import { RECORD_TYPES, TYPE_META, monthLabel } from '@/features/healthrecords/utils/healthFormat';
import HealthRecordCard from '@/features/healthrecords/components/HealthRecordCard';
import HealthSummaryCard from '@/features/healthrecords/components/HealthSummaryCard';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import { speciesEmoji } from '@/lib/media';

const TABS = [
  { value: 'ALL', label: 'All', icon: 'clipboard' },
  ...RECORD_TYPES.map((t) => ({ value: t, label: TYPE_META[t].tab, icon: TYPE_META[t].icon })),
];

/** Groups records (already newest first) into [{ month: "March 2026", items: [...] }]. */
function groupByMonth(records) {
  const groups = [];
  for (const r of records) {
    const month = monthLabel(r.recordDate);
    const last = groups[groups.length - 1];
    if (last && last.month === month) last.items.push(r);
    else groups.push({ month, items: [r] });
  }
  return groups;
}

export default function HealthRecordsPage() {
  const { user } = useAuth();
  const [pets, setPets] = useState(null);
  const [petId, setPetId] = useState('');
  const [tab, setTab] = useState('ALL');
  const [records, setRecords] = useState([]);
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [summaryLoading, setSummaryLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [summaryKey, setSummaryKey] = useState(0);

  // Pets do not depend on the filters, so load them once
  useEffect(() => {
    api('/api/pets')
      .then(setPets)
      .catch((e) => {
        setPets([]);
        setError(e.message);
      });
  }, []);

  // Records follow the pet and the tab. "cancelled" drops answers to a filter the user already left.
  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    const params = new URLSearchParams();
    if (petId) params.set('petId', petId);
    if (tab !== 'ALL') params.set('type', tab);
    const query = params.toString() ? `?${params}` : '';
    api(`/api/health-records${query}`)
      .then((list) => {
        if (cancelled) return;
        setRecords(list);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [petId, tab, reloadKey]);

  // The summary only follows the pet
  useEffect(() => {
    let cancelled = false;
    setSummaryLoading(true);
    api(`/api/health-records/summary${petId ? `?petId=${petId}` : ''}`)
      .then((s) => !cancelled && setSummary(s))
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setSummaryLoading(false));
    return () => {
      cancelled = true;
    };
  }, [petId, reloadKey, summaryKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  // Follow-up marked done/undone: swap in the updated record and refresh only the summary (next follow-up)
  const handleChanged = useCallback((updated) => {
    setRecords((list) => list.map((r) => (r.id === updated.id ? updated : r)));
    setSummaryKey((k) => k + 1);
  }, []);

  const handleDeleted = useCallback(
    (id) => {
      setRecords((list) => list.filter((r) => r.id !== id));
      reload(); // refresh the summary and counts
    },
    [reload]
  );

  const petName = pets?.find((p) => String(p.id) === petId)?.name;
  const addParams = new URLSearchParams();
  if (petId) addParams.set('petId', petId);
  if (tab !== 'ALL') addParams.set('type', tab);
  const addHref = `/health-records/new${addParams.toString() ? `?${addParams}` : ''}`;
  const tabCount = (key) => (key === 'ALL' ? summary?.totalRecords : summary?.countsByType?.[key]);
  const noPets = pets !== null && pets.length === 0;

  return (
    <div className="space-y-6">
      <PageHeader
        icon="clipboard"
        tone="blue"
        pets={['cat', 'dog']}
        title="Health records"
        subtitle={`Hi ${user.fullName.split(' ')[0]}! Keep illnesses, allergies, treatments and vet visits in one place.`}
        action={noPets ? { label: 'Add a pet first', href: '/pets/new', icon: 'plus' } : { label: 'Add a health record', href: addHref, icon: 'plus' }}
      />

      <ModuleTiles of="health" />

      <OptionCards
        legend="Which pet do you want to see?"
        compact
        columns={4}
        options={[
          { value: '', label: 'All pets', icon: 'paw' },
          ...(pets || []).map((p) => ({ value: String(p.id), label: p.name, icon: speciesEmoji(p.species) })),
        ]}
        value={petId}
        onChange={setPetId}
        disabled={pets === null}
      />

      {error && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">
          <span>{error}</span>
          <button type="button" onClick={reload} className="text-btn !text-danger-700 underline">
            Try again
          </button>
        </div>
      )}

      <HealthSummaryCard summary={summary} loading={summaryLoading} allPets={!petId} petName={petName} />

      <section className="card p-4 sm:p-5">
        <h2 className="section-title">Health story</h2>
        <p className="mb-3 text-sm text-slate-600">Newest first.</p>

        <Tabs label="Record type" tabs={TABS.map((t) => ({ ...t, count: tabCount(t.value) }))} value={tab} onChange={setTab} className="mb-4" />

        <div id="hr-timeline" role="tabpanel" aria-busy={loading}>
          {loading ? (
            <Spinner />
          ) : error && records.length === 0 ? (
            <p className="rounded-xl border-2 border-dashed border-danger-100 px-4 py-10 text-center text-sm text-slate-600">
              The records could not be loaded. Use &quot;Try again&quot; above.
            </p>
          ) : records.length === 0 ? (
            <div className="flex flex-col items-center gap-3 rounded-xl border-2 border-dashed border-brand-100 px-4 py-10 text-center">
              <span className="text-5xl" aria-hidden>
                <Emoji name={tab === 'ALL' ? 'clipboard' : TYPE_META[tab].icon} decorative />
              </span>
              <h3 className="text-lg font-bold text-brand-900">
                {noPets
                  ? 'No pets yet'
                  : tab === 'ALL'
                    ? 'No health records yet'
                    : `No ${TYPE_META[tab].tab.toLowerCase()} recorded`}
              </h3>
              <p className="max-w-sm text-sm text-slate-600">
                {noPets
                  ? 'Create a pet first, then keep its health history here.'
                  : 'Add allergies, treatments and vet visits so the important details are always at hand.'}
              </p>
              <Link href={noPets ? '/pets/new' : addHref} className="btn-primary">
                <Emoji name="plus" size={20} decorative /> {noPets ? 'Add a pet' : 'Add a health record'}
              </Link>
            </div>
          ) : (
            <ol className="space-y-6">
              {groupByMonth(records).map((g) => (
                <li key={g.month}>
                  <h3 className="mb-2 text-xs font-bold uppercase tracking-wide text-slate-600">{g.month}</h3>
                  <ol className="relative space-y-3 border-l-2 border-brand-100 pl-4 sm:pl-5">
                    {g.items.map((r) => (
                      <li key={r.id} className="relative">
                        <span
                          aria-hidden
                          className={`absolute -left-[23px] top-5 h-3 w-3 rounded-full ring-4 ring-white sm:-left-[27px] ${
                            TYPE_META[r.type]?.dot || 'bg-brand-600'
                          }`}
                        />
                        <HealthRecordCard record={r} onDeleted={handleDeleted} onChanged={handleChanged} />
                      </li>
                    ))}
                  </ol>
                </li>
              ))}
            </ol>
          )}
        </div>
      </section>
    </div>
  );
}
