'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { formatDuration, formatPrice, numberOrNull, providerTypeMeta } from '@/lib/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Stars } from '@/components/care/CareUi';
import Spinner from '@/components/Spinner';

const EMPTY_OFFERING = { name: '', description: '', price: '', durationMinutes: '60', active: true };

function profileForm(p) {
  return {
    businessName: p.businessName || '',
    description: p.description || '',
    city: p.city || '',
    area: p.area || '',
    address: p.address || '',
    latitude: p.latitude ?? '',
    longitude: p.longitude ?? '',
    phone: p.phone || '',
    openingHours: p.openingHours || '',
    active: p.active,
  };
}

export default function ProviderDashboardPage() {
  const { user, isProvider, loading: authLoading } = useAuth();
  const [profile, setProfile] = useState(null);
  const [offerings, setOfferings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (authLoading || !isProvider) {
      setLoading(false);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    Promise.all([api('/api/provider/profile'), api('/api/provider/offerings')])
      .then(([p, o]) => {
        if (cancelled) return;
        setProfile(p);
        setOfferings(o || []);
        setError('');
      })
      .catch((e) => !cancelled && setError(e.message))
      .finally(() => !cancelled && setLoading(false));
    return () => {
      cancelled = true;
    };
  }, [authLoading, isProvider, reloadKey]);

  const reload = useCallback(() => setReloadKey((k) => k + 1), []);

  if (authLoading || (loading && !profile)) return <Spinner />;
  if (!isProvider) {
    return (
      <EmptyState emoji="🔒" title="Provider accounts only">
        This page is for service provider accounts.
      </EmptyState>
    );
  }
  if (!profile) return <ErrorBanner message={error || 'Could not load your profile'} onRetry={reload} />;

  const meta = providerTypeMeta(profile.type);
  const isTransport = profile.type === 'TRANSPORT';

  return (
    <div className="space-y-6">
      <ModuleHeader
        badge={`Module 3 · ${meta.label}`}
        title={profile.businessName}
        subtitle={`Welcome back, ${user?.fullName?.split(' ')[0] || 'there'}.`}
      >
        {isTransport ? (
          <Link href="/provider/transport" className="btn-primary">
            Transport board
          </Link>
        ) : (
          <Link href="/provider/bookings" className="btn-primary">
            Booking inbox
          </Link>
        )}
      </ModuleHeader>

      <ErrorBanner message={error} onRetry={reload} />

      <div className="grid gap-4 sm:grid-cols-4">
        <Stat label="Status" value={profile.active ? 'Open' : 'Paused'} tone={profile.active ? 'text-emerald-700' : 'text-slate-500'} />
        <Stat label="New requests" value={profile.requestedBookings} />
        <Stat label="Confirmed" value={profile.confirmedBookings} />
        <div className="card p-4">
          <p className="text-xs font-semibold uppercase text-slate-400">Rating</p>
          <div className="mt-1">
            <Stars value={profile.averageRating} count={profile.ratingCount} />
          </div>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <ProfileEditor profile={profile} onSaved={setProfile} />
        {isTransport ? (
          <div className="card space-y-2 p-5">
            <h2 className="text-lg font-bold text-slate-900">Transport jobs</h2>
            <p className="text-sm text-slate-600">
              Transport providers do not list bookable services. Open requests from pet owners appear on the transport
              board, and owners in your city get matched to you by the city on your profile.
            </p>
            <Link href="/provider/transport" className="btn-outline inline-block">
              Open the board
            </Link>
          </div>
        ) : (
          <OfferingsManager offerings={offerings} setOfferings={setOfferings} onChanged={reload} />
        )}
      </div>
    </div>
  );
}

function Stat({ label, value, tone = 'text-slate-900' }) {
  return (
    <div className="card p-4">
      <p className="text-xs font-semibold uppercase text-slate-400">{label}</p>
      <p className={`mt-1 text-2xl font-extrabold ${tone}`}>{value}</p>
    </div>
  );
}

function ProfileEditor({ profile, onSaved }) {
  const [form, setForm] = useState(() => profileForm(profile));
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);

  const set = (key) => (e) => {
    setSaved(false);
    setForm((f) => ({ ...f, [key]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }));
  };

  async function save(e) {
    e.preventDefault();
    setSaving(true);
    setError('');
    setFieldErrors({});
    try {
      const updated = await api('/api/provider/profile', {
        method: 'PUT',
        body: { ...form, latitude: numberOrNull(form.latitude), longitude: numberOrNull(form.longitude) },
      });
      onSaved(updated);
      setForm(profileForm(updated));
      setSaved(true);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  }

  async function upload(e) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setUploading(true);
    setError('');
    try {
      const body = new FormData();
      body.append('file', file);
      onSaved(await api('/api/provider/photo', { method: 'POST', body }));
    } catch (err) {
      setError(err.message);
    } finally {
      setUploading(false);
    }
  }

  function fillLocation() {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      setError('Your browser cannot share its location.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) =>
        setForm((f) => ({
          ...f,
          latitude: Math.round(pos.coords.latitude * 1e5) / 1e5,
          longitude: Math.round(pos.coords.longitude * 1e5) / 1e5,
        })),
      () => setError('Location permission was denied.'),
      { timeout: 10000 }
    );
  }

  return (
    <form onSubmit={save} className="card space-y-4 p-5">
      <div className="flex items-center justify-between gap-3">
        <h2 className="text-lg font-bold text-slate-900">Business profile</h2>
        <label className="flex items-center gap-2 text-sm font-semibold text-slate-700">
          <input type="checkbox" className="h-4 w-4 accent-brand-700" checked={!!form.active} onChange={set('active')} />
          Taking new requests
        </label>
      </div>

      <div className="flex items-center gap-3">
        {profile.photoUrl ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={profile.photoUrl} alt="" className="h-16 w-16 rounded-xl object-cover" />
        ) : (
          <div className="flex h-16 w-16 items-center justify-center rounded-xl bg-brand-50 text-3xl" aria-hidden="true">
            {providerTypeMeta(profile.type).emoji}
          </div>
        )}
        <label className="btn-outline cursor-pointer">
          {uploading ? 'Uploading...' : 'Change photo'}
          <input type="file" accept="image/jpeg,image/png,image/webp,image/gif" className="hidden" onChange={upload} disabled={uploading} />
        </label>
      </div>

      <div>
        <label className="label">Business name</label>
        <input className="input" value={form.businessName} onChange={set('businessName')} maxLength={120} required />
        <FieldError errors={fieldErrors} name="businessName" />
      </div>
      <div>
        <label className="label">Description</label>
        <textarea className="input min-h-[80px]" value={form.description} onChange={set('description')} maxLength={1000} />
        <FieldError errors={fieldErrors} name="description" />
      </div>
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label className="label">City</label>
          <input className="input" value={form.city} onChange={set('city')} maxLength={80} required />
          <FieldError errors={fieldErrors} name="city" />
        </div>
        <div>
          <label className="label">Area</label>
          <input className="input" value={form.area} onChange={set('area')} maxLength={80} placeholder="e.g. Dhanmondi" />
          <FieldError errors={fieldErrors} name="area" />
        </div>
      </div>
      <div>
        <label className="label">Address</label>
        <input className="input" value={form.address} onChange={set('address')} maxLength={250} />
        <FieldError errors={fieldErrors} name="address" />
      </div>
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label className="label">Latitude</label>
          <input className="input" type="number" step="any" value={form.latitude} onChange={set('latitude')} />
          <FieldError errors={fieldErrors} name="latitude" />
        </div>
        <div>
          <label className="label">Longitude</label>
          <input className="input" type="number" step="any" value={form.longitude} onChange={set('longitude')} />
          <FieldError errors={fieldErrors} name="longitude" />
        </div>
      </div>
      <button type="button" className="text-sm font-semibold text-brand-700 hover:underline" onClick={fillLocation}>
        📍 Use my current location (lets owners sort by distance)
      </button>
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label className="label">Phone</label>
          <input className="input" value={form.phone} onChange={set('phone')} maxLength={30} />
          <FieldError errors={fieldErrors} name="phone" />
        </div>
        <div>
          <label className="label">Opening hours</label>
          <input className="input" value={form.openingHours} onChange={set('openingHours')} maxLength={120} placeholder="Sat-Thu 9am-8pm" />
          <FieldError errors={fieldErrors} name="openingHours" />
        </div>
      </div>

      {error && Object.keys(fieldErrors).length === 0 && (
        <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
      )}
      {saved && <p className="rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700">Profile saved.</p>}
      <button type="submit" className="btn-primary" disabled={saving}>
        {saving ? 'Saving...' : 'Save profile'}
      </button>
    </form>
  );
}

function OfferingsManager({ offerings, setOfferings, onChanged }) {
  const [editingId, setEditingId] = useState(null); // null: none, 'new' or an id
  const [form, setForm] = useState(EMPTY_OFFERING);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const set = (key) => (e) =>
    setForm((f) => ({ ...f, [key]: e.target.type === 'checkbox' ? e.target.checked : e.target.value }));

  function startNew() {
    setEditingId('new');
    setForm(EMPTY_OFFERING);
    setFieldErrors({});
    setError('');
  }

  function startEdit(o) {
    setEditingId(o.id);
    setForm({
      name: o.name,
      description: o.description || '',
      price: o.price ?? '',
      durationMinutes: String(o.durationMinutes),
      active: o.active,
    });
    setFieldErrors({});
    setError('');
  }

  async function save(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    setFieldErrors({});
    const body = {
      name: form.name,
      description: form.description,
      price: numberOrNull(form.price),
      durationMinutes: numberOrNull(form.durationMinutes),
      active: form.active,
    };
    try {
      if (editingId === 'new') {
        const created = await api('/api/provider/offerings', { method: 'POST', body });
        setOfferings((list) => [...list, created]);
      } else {
        const updated = await api(`/api/provider/offerings/${editingId}`, { method: 'PUT', body });
        setOfferings((list) => list.map((o) => (o.id === updated.id ? updated : o)));
      }
      setEditingId(null);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setBusy(false);
    }
  }

  async function remove(o) {
    if (!window.confirm(`Remove "${o.name}"?`)) return;
    setBusy(true);
    setError('');
    try {
      const res = await api(`/api/provider/offerings/${o.id}`, { method: 'DELETE' });
      if (res?.deleted) setOfferings((list) => list.filter((x) => x.id !== o.id));
      else onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card space-y-4 p-5">
      <div className="flex items-center justify-between">
        <h2 className="text-lg font-bold text-slate-900">Services you offer</h2>
        {editingId === null && (
          <button type="button" className="btn-primary" onClick={startNew}>
            + Add service
          </button>
        )}
      </div>
      {error && editingId === null && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      {editingId !== null && (
        <form onSubmit={save} className="space-y-3 rounded-xl bg-slate-50 p-3">
          <div>
            <label className="label">Name</label>
            <input className="input" value={form.name} onChange={set('name')} maxLength={80} required />
            <FieldError errors={fieldErrors} name="name" />
          </div>
          <div>
            <label className="label">Description</label>
            <textarea className="input min-h-[60px]" value={form.description} onChange={set('description')} maxLength={500} />
            <FieldError errors={fieldErrors} name="description" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label">Price (৳, empty = ask)</label>
              <input className="input" type="number" min={0} step="0.01" value={form.price} onChange={set('price')} />
              <FieldError errors={fieldErrors} name="price" />
            </div>
            <div>
              <label className="label">Duration (minutes)</label>
              <input className="input" type="number" min={15} max={480} step={5} value={form.durationMinutes} onChange={set('durationMinutes')} required />
              <FieldError errors={fieldErrors} name="durationMinutes" />
            </div>
          </div>
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" className="h-4 w-4 accent-brand-700" checked={!!form.active} onChange={set('active')} />
            Visible to pet owners
          </label>
          {error && Object.keys(fieldErrors).length === 0 && (
            <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>
          )}
          <div className="flex gap-2">
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Saving...' : 'Save'}
            </button>
            <button type="button" className="btn-outline" onClick={() => setEditingId(null)} disabled={busy}>
              Cancel
            </button>
          </div>
        </form>
      )}

      {offerings.length === 0 ? (
        <p className="text-sm text-slate-500">No services yet. Add your first one so owners can book it.</p>
      ) : (
        <ul className="divide-y divide-slate-100">
          {offerings.map((o) => (
            <li key={o.id} className="flex items-start justify-between gap-3 py-3">
              <div className={o.active ? '' : 'opacity-60'}>
                <p className="font-semibold text-slate-800">
                  {o.name} {!o.active && <span className="badge bg-slate-100 text-slate-500">Hidden</span>}
                </p>
                {o.description && <p className="text-sm text-slate-500">{o.description}</p>}
                <p className="text-xs text-slate-400">
                  {formatPrice(o.price)} · {formatDuration(o.durationMinutes)}
                </p>
              </div>
              <div className="flex shrink-0 gap-2">
                <button type="button" className="text-sm font-semibold text-brand-700 hover:underline" onClick={() => startEdit(o)} disabled={busy}>
                  Edit
                </button>
                <button type="button" className="text-sm font-semibold text-red-600 hover:underline" onClick={() => remove(o)} disabled={busy}>
                  Remove
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
      <p className="text-[11px] text-slate-500">
        Services with past bookings are hidden instead of deleted, so those bookings keep their details.
      </p>
    </div>
  );
}
