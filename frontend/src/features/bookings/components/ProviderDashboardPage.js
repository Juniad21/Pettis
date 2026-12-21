// Home page and profile of a provider.
// Feature: Services and Bookings.
'use client';

import { useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/AuthContext';
import { formatDuration, formatPrice, numberOrNull, providerTypeMeta } from '@/features/bookings/utils/serviceFormat';
import { EmptyState, ErrorBanner, FieldError, ModuleHeader, Stars } from '@/components/ui/CareUi';
import ModuleTiles from '@/components/ModuleTiles';
import Spinner from '@/components/ui/Spinner';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import { confirmAction } from '@/components/ui/Modal';
import PhotoPicker from '@/components/ui/PhotoPicker';
import StatCard from '@/components/ui/StatCard';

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
      <EmptyState emoji="lock" title="Provider accounts only">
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
        icon={meta.icon}
        title={profile.businessName}
        subtitle={`Welcome back, ${user?.fullName?.split(' ')[0] || 'there'}.`}
      >
        {isTransport ? (
          <Link href="/provider/transport" className="btn-accent btn-lg">
            <Emoji name="van" decorative /> See transport requests
          </Link>
        ) : (
          <Link href="/provider/bookings" className="btn-accent btn-lg">
            <Emoji name="calendar" decorative /> See booking requests
          </Link>
        )}
      </ModuleHeader>

      <ModuleTiles of="provider" />

      <ErrorBanner message={error} onRetry={reload} />

      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatCard icon={profile.active ? 'check' : 'pause'} label="Status" value={profile.active ? 'Open' : 'Paused'} />
        <StatCard icon="mail-in" label="New requests" value={profile.requestedBookings} />
        <StatCard icon="calendar" label="Confirmed" value={profile.confirmedBookings} />
        <div className="card p-5">
          <p className="text-sm font-semibold text-slate-600">Rating</p>
          <div className="mt-2">
            <Stars value={profile.averageRating} count={profile.ratingCount} />
          </div>
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <ProfileEditor profile={profile} onSaved={setProfile} />
        {isTransport ? (
          <div className="card space-y-2 p-5">
            <h2 className="text-lg font-bold text-brand-900">Transport jobs</h2>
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

  async function upload(file) {
    setUploading(true);
    setError('');
    setFieldErrors({});
    try {
      const body = new FormData();
      body.append('file', file);
      onSaved(await api('/api/provider/photo', { method: 'POST', body }));
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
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
        <h2 className="text-lg font-bold text-brand-900">Business profile</h2>
        <label className="flex items-center gap-2 text-sm font-semibold text-slate-700">
          <input type="checkbox" className="h-4 w-4 accent-brand-700" checked={!!form.active} onChange={set('active')} />
          Taking new requests
        </label>
      </div>

      <PhotoPicker
        label="Photo of your business"
        photoUrl={profile.photoUrl}
        onFile={upload}
        uploading={uploading}
        error={fieldErrors.file}
        fallbackEmoji={providerTypeMeta(profile.type).icon}
      />

      <div>
        <label className="label" htmlFor="provider-dashboard-business-name">Business name</label>
        <input id="provider-dashboard-business-name" className="input" value={form.businessName} onChange={set('businessName')} maxLength={120} required />
        <FieldError errors={fieldErrors} name="businessName" />
      </div>
      <div>
        <label className="label" htmlFor="provider-dashboard-description">Description</label>
        <textarea id="provider-dashboard-description" className="input min-h-[80px]" value={form.description} onChange={set('description')} maxLength={1000} />
        <FieldError errors={fieldErrors} name="description" />
      </div>
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label className="label" htmlFor="provider-dashboard-city">City</label>
          <input id="provider-dashboard-city" className="input" value={form.city} onChange={set('city')} maxLength={80} required />
          <FieldError errors={fieldErrors} name="city" />
        </div>
        <div>
          <label className="label" htmlFor="provider-dashboard-area">Area</label>
          <input id="provider-dashboard-area" className="input" value={form.area} onChange={set('area')} maxLength={80} placeholder="e.g. Dhanmondi" />
          <FieldError errors={fieldErrors} name="area" />
        </div>
      </div>
      <div>
        <label className="label" htmlFor="provider-dashboard-address">Address</label>
        <input id="provider-dashboard-address" className="input" value={form.address} onChange={set('address')} maxLength={250} />
        <FieldError errors={fieldErrors} name="address" />
      </div>
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label className="label" htmlFor="provider-dashboard-latitude">Latitude</label>
          <input id="provider-dashboard-latitude" className="input" type="number" step="any" value={form.latitude} onChange={set('latitude')} />
          <FieldError errors={fieldErrors} name="latitude" />
        </div>
        <div>
          <label className="label" htmlFor="provider-dashboard-longitude">Longitude</label>
          <input id="provider-dashboard-longitude" className="input" type="number" step="any" value={form.longitude} onChange={set('longitude')} />
          <FieldError errors={fieldErrors} name="longitude" />
        </div>
      </div>
      <button type="button" className="text-btn" onClick={fillLocation}>
        <Emoji name="pin" decorative /> Use my current location (lets owners sort by distance)
      </button>
      <div className="grid grid-cols-2 gap-3">
        <div>
          <label className="label" htmlFor="provider-dashboard-phone">Phone</label>
          <input id="provider-dashboard-phone" className="input" value={form.phone} onChange={set('phone')} maxLength={30} />
          <FieldError errors={fieldErrors} name="phone" />
        </div>
        <div>
          <label className="label" htmlFor="provider-dashboard-opening-hours">Opening hours</label>
          <input id="provider-dashboard-opening-hours" className="input" value={form.openingHours} onChange={set('openingHours')} maxLength={120} placeholder="Sat-Thu 9am-8pm" />
          <FieldError errors={fieldErrors} name="openingHours" />
        </div>
      </div>

      {error && Object.keys(fieldErrors).length === 0 && (
        <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
      )}
      {saved && <p className="rounded-lg bg-mint-100 px-3 py-2 text-sm text-brand-800">Profile saved.</p>}
      <Button type="submit" icon="check" loading={saving}>
        Save profile
      </Button>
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
    if (!(await confirmAction(`Remove "${o.name}"?`))) return;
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
    <div id="services" className="card scroll-mt-24 space-y-4 p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="section-title">Services you offer</h2>
        {editingId === null && (
          <button type="button" className="btn-primary" onClick={startNew}>
            <Emoji name="plus" size={20} decorative /> Add service
          </button>
        )}
      </div>
      {error && editingId === null && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      {editingId !== null && (
        <form onSubmit={save} className="space-y-3 rounded-xl bg-slate-50 p-3">
          <div>
            <label className="label" htmlFor="provider-dashboard-name">Name of the service</label>
            <input id="provider-dashboard-name" className="input" value={form.name} onChange={set('name')} maxLength={80} required />
            <FieldError errors={fieldErrors} name="name" />
          </div>
          <div>
            <label className="label" htmlFor="provider-dashboard-description-2">Description</label>
            <textarea id="provider-dashboard-description-2" className="input min-h-[60px]" value={form.description} onChange={set('description')} maxLength={500} />
            <FieldError errors={fieldErrors} name="description" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="provider-dashboard-price">Price (৳, empty = ask)</label>
              <input id="provider-dashboard-price" className="input" type="number" min={0} step="0.01" value={form.price} onChange={set('price')} />
              <FieldError errors={fieldErrors} name="price" />
            </div>
            <div>
              <label className="label" htmlFor="provider-dashboard-duration">Duration (minutes)</label>
              <input id="provider-dashboard-duration" className="input" type="number" min={15} max={480} step={5} value={form.durationMinutes} onChange={set('durationMinutes')} required />
              <FieldError errors={fieldErrors} name="durationMinutes" />
            </div>
          </div>
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" className="h-4 w-4 accent-brand-700" checked={!!form.active} onChange={set('active')} />
            Visible to pet owners
          </label>
          {error && Object.keys(fieldErrors).length === 0 && (
            <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>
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
        <p className="text-sm text-slate-600">No services yet. Add your first one so owners can book it.</p>
      ) : (
        <ul className="divide-y divide-slate-100">
          {offerings.map((o) => (
            <li key={o.id} className="flex items-start justify-between gap-3 py-3">
              <div className={o.active ? '' : 'opacity-60'}>
                <p className="font-semibold text-slate-800">
                  {o.name} {!o.active && <span className="badge bg-slate-100 text-slate-600">Hidden</span>}
                </p>
                {o.description && <p className="text-sm text-slate-600">{o.description}</p>}
                <p className="text-sm text-slate-600">
                  {formatPrice(o.price)} · {formatDuration(o.durationMinutes)}
                </p>
              </div>
              <div className="flex shrink-0 gap-2">
                <button type="button" className="text-btn" onClick={() => startEdit(o)} disabled={busy}>
                  Edit
                </button>
                <button type="button" className="text-btn !text-danger-700" onClick={() => remove(o)} disabled={busy}>
                  Remove
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
      <p className="text-sm text-slate-600">
        Services with past bookings are hidden instead of deleted, so those bookings keep their details.
      </p>
    </div>
  );
}
