// Home page of a volunteer.
// Feature: Volunteers, Rescue and Foster.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import ModuleTiles from '@/components/ModuleTiles';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';
import { useAuth } from '@/lib/AuthContext';
import {
  CONDITIONS,
  RESCUE_STATUS,
  VOLUNTEER_SKILLS,
  VOLUNTEER_STATUS,
  numberOrNull,
  skillLabel,
} from '@/features/rescue/utils/rescueFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader } from '@/components/ui/CareUi';
import { Chip, LocationButton, SuccessBanner, VolunteersOnly } from '@/features/rescue/components/RescueUi';
import StatCard from '@/components/ui/StatCard';
import Spinner from '@/components/ui/Spinner';
import Emoji from '@/components/ui/Emoji';
import DateTimeBadge from '@/components/ui/DateTimeBadge';

export default function VolunteerDashboardPage() {
  const { isVolunteer } = useAuth();
  const [profile, setProfile] = useState(null);
  const [stats, setStats] = useState(null);
  const [cases, setCases] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [editing, setEditing] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!isVolunteer) return undefined;
    let cancelled = false;
    setLoading(true);
    Promise.all([
      api('/api/volunteer/profile').catch((e) => (e.status === 404 ? null : Promise.reject(e))),
      api('/api/volunteer/stats'),
      api('/api/volunteer/cases?mine=true&size=20'),
    ])
      .then(([p, s, c]) => {
        if (cancelled) return;
        setProfile(p);
        setEditing(!p);
        setStats(s);
        setCases((c?.items || []).filter((x) => x.status === 'CLAIMED' || x.status === 'IN_PROGRESS'));
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [isVolunteer, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  async function changeStatus(status) {
    const before = profile;
    setNotice('');
    setError('');
    setProfile((p) => ({ ...p, status })); // show the change at once, undo it if the server says no
    try {
      const p = await api('/api/volunteer/status', { method: 'PATCH', body: { status } });
      setProfile(p);
      setStats((s) => (s ? { ...s, status: p.status } : s));
      setNotice(`You are now ${VOLUNTEER_STATUS[status].label.toLowerCase()}.`);
    } catch (e) {
      setProfile(before);
      setError(e.message);
    }
  }

  if (!isVolunteer) return <VolunteersOnly />;

  return (
    <div className="space-y-6">
      <ModuleHeader
        icon="raised-hand"
        title="Volunteer dashboard"
        subtitle="Thank you for helping animals in need. Pick up rescue cases, scan tags and foster when you can."
      >
        <Link href="/volunteer/cases" className="btn-primary">
          Browse rescue cases
        </Link>
        <Link href="/volunteer/scan" className="btn-outline">
          <Emoji name="tag" decorative /> Scan a pet tag
        </Link>
      </ModuleHeader>

      <ModuleTiles of="volunteer" />

      <SuccessBanner message={notice} />
      <ErrorBanner message={error} onRetry={reload} />

      {loading && !stats ? (
        <Spinner />
      ) : (
        <>
          {profile && (
            <div className="card p-5">
              <OptionCards
                legend="Can you help today?"
                options={Object.entries(VOLUNTEER_STATUS).map(([value, m]) => ({ value, label: m.label, icon: m.icon }))}
                value={profile.status}
                onChange={changeStatus}
                columns={3}
                hint={`Only available volunteers hear about new animals. You become busy at ${stats?.maxActiveCases ?? 3} active cases.`}
              />
            </div>
          )}

          {stats && (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <StatCard icon="lifebuoy" label="Rescues completed" value={stats.rescuesCompleted} />
              <StatCard icon="house" label="Fosters completed" value={stats.fostersCompleted} />
              <StatCard icon="clipboard" label="My active cases" value={`${stats.activeCases} / ${stats.maxActiveCases}`} />
              <StatCard icon="paw" label="Open cases on the board" value={stats.openCases} />
            </div>
          )}

          <section className="space-y-3">
            <h2 className="text-xl font-bold text-brand-900">My claimed cases</h2>
            {cases.length === 0 ? (
              <EmptyState emoji="paw" title="No active cases">
                Claim an open case from the{' '}
                <Link href="/volunteer/cases" className="font-semibold text-brand-700 hover:underline">
                  case board
                </Link>
                .
              </EmptyState>
            ) : (
              <ul className="auto-grid auto-grid-wide">
                {cases.map((c) => (
                  <li key={c.id}>
                    <Link href={`/volunteer/cases/${c.id}`} className="card card-link block space-y-1 p-4">
                      <div className="flex flex-wrap gap-2">
                        <Chip meta={RESCUE_STATUS} value={c.status} />
                        <Chip meta={CONDITIONS} value={c.condition} />
                      </div>
                      <p className="font-semibold text-slate-900">
                        {c.petName ? `${c.petName} (${c.species})` : c.species} · {c.address}
                      </p>
                      <p className="line-clamp-2 text-sm text-slate-600">{c.description}</p>
                      <p className="flex flex-wrap items-center gap-x-3 text-sm text-slate-600">
                        Updated <DateTimeBadge value={c.updatedAt} column />
                      </p>
                    </Link>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="text-xl font-bold text-brand-900">My volunteer profile</h2>
              {profile && !editing && (
                <button type="button" className="btn-outline" onClick={() => setEditing(true)}>
                  Edit profile
                </button>
              )}
            </div>
            {editing ? (
              <ProfileForm
                profile={profile}
                onCancel={profile ? () => setEditing(false) : undefined}
                onSaved={(p) => {
                  setProfile(p);
                  setEditing(false);
                  setNotice('Profile saved.');
                  reload();
                }}
              />
            ) : (
              profile && (
                <div className="card space-y-2 p-4 text-sm text-slate-700">
                  <p>
                    <strong>{profile.fullName}</strong> · {[profile.area, profile.city].filter(Boolean).join(', ')} · within{' '}
                    {profile.radiusKm} km
                  </p>
                  <div className="flex flex-wrap gap-1.5">
                    {profile.skills.map((s) => (
                      <span key={s} className="badge bg-mint-100 text-brand-700">
                        {skillLabel(s)}
                      </span>
                    ))}
                    {profile.hasVehicle && <span className="badge bg-slate-100 text-slate-600"><Emoji name="car" decorative /> Has vehicle</span>}
                    {profile.canFoster && (
                      <span className="badge bg-slate-100 text-slate-600"><Emoji name="house" decorative /> Can foster {profile.fosterCapacity}</span>
                    )}
                  </div>
                  {profile.bio && <p className="text-slate-600">{profile.bio}</p>}
                  <p className="text-sm text-slate-600">
                    Phone {profile.phone || 'not set'} (private: only shared with the people whose case or foster request you take on).
                  </p>
                </div>
              )
            )}
          </section>
        </>
      )}
    </div>
  );
}

function ProfileForm({ profile, onCancel, onSaved }) {
  const [form, setForm] = useState({
    city: profile?.city || '',
    area: profile?.area || '',
    latitude: profile?.latitude ?? null,
    longitude: profile?.longitude ?? null,
    radiusKm: String(profile?.radiusKm ?? 15),
    skills: profile?.skills || [],
    hasVehicle: profile?.hasVehicle || false,
    canFoster: profile?.canFoster || false,
    fosterCapacity: String(profile?.fosterCapacity ?? 1),
    bio: profile?.bio || '',
    phone: profile?.phone || '',
  });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const set = (key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
    setForm((f) => ({ ...f, [key]: value }));
  };


  async function submit(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFieldErrors({});
    try {
      const saved = await api('/api/volunteer/profile', {
        method: 'PUT',
        body: {
          ...form,
          radiusKm: numberOrNull(form.radiusKm),
          fosterCapacity: numberOrNull(form.fosterCapacity),
        },
      });
      onSaved(saved);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} className="card space-y-4 p-4">
      <div className="grid gap-3 sm:grid-cols-3">
        <div>
          <label className="label" htmlFor="volunteer-dashboard-city">City</label>
          <input id="volunteer-dashboard-city" className="input" value={form.city} onChange={set('city')} maxLength={80} required />
          <FieldError errors={fieldErrors} name="city" />
        </div>
        <div>
          <label className="label" htmlFor="volunteer-dashboard-area">Area</label>
          <input id="volunteer-dashboard-area" className="input" value={form.area} onChange={set('area')} maxLength={80} />
          <FieldError errors={fieldErrors} name="area" />
        </div>
        <div>
          <label className="label" htmlFor="volunteer-dashboard-help-within">Help within (km)</label>
          <input id="volunteer-dashboard-help-within" className="input" type="number" min={1} max={100} value={form.radiusKm} onChange={set('radiusKm')} />
          <FieldError errors={fieldErrors} name="radiusKm" />
        </div>
      </div>
      <OptionCards
        legend="What can you do? (choose as many as you like)"
        options={VOLUNTEER_SKILLS}
        value={form.skills}
        onChange={(skills) => setForm((f) => ({ ...f, skills }))}
        columns={3}
        multiple
        error={fieldErrors.skills}
      />
      <OptionCards
        legend="Extra help"
        options={[
          { value: 'hasVehicle', label: 'I have a vehicle', icon: 'car' },
          { value: 'canFoster', label: 'I can foster an animal at home', icon: 'house' },
        ]}
        value={['hasVehicle', 'canFoster'].filter((k) => form[k])}
        onChange={(list) => setForm((f) => ({ ...f, hasVehicle: list.includes('hasVehicle'), canFoster: list.includes('canFoster') }))}
        columns={2}
        multiple
      />
      <div className="flex flex-wrap items-center gap-4 text-sm text-slate-700">
        {form.canFoster && (
          <label className="flex items-center gap-2">
            Up to
            <input className="input w-20" type="number" min={0} max={5} value={form.fosterCapacity} onChange={set('fosterCapacity')} />
            animals
          </label>
        )}
      </div>
      <FieldError errors={fieldErrors} name="fosterCapacity" />
      <div className="grid gap-3 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="volunteer-dashboard-phone">Phone (private)</label>
          <input id="volunteer-dashboard-phone" className="input" value={form.phone} onChange={set('phone')} maxLength={30} />
          <FieldError errors={fieldErrors} name="phone" />
        </div>
        <div className="flex items-end">
          <LocationButton
            located={form.latitude !== null}
            label="Set my base location"
            onLocated={({ lat, lng }) => setForm((f) => ({ ...f, latitude: lat, longitude: lng }))}
          />
        </div>
      </div>
      <FieldError errors={fieldErrors} name="latitude" />
      <div>
        <label className="label" htmlFor="volunteer-dashboard-short-bio">Short bio</label>
        <textarea id="volunteer-dashboard-short-bio" className="input" rows={2} value={form.bio} onChange={set('bio')} maxLength={500} />
        <FieldError errors={fieldErrors} name="bio" />
      </div>
      <ErrorBanner message={error} />
      <div className="flex justify-end gap-2">
        {onCancel && (
          <button type="button" className="btn-outline" onClick={onCancel}>
            Cancel
          </button>
        )}
        <Button type="submit" icon="check" loading={saving}>
          Save my profile
        </Button>
      </div>
    </form>
  );
}
