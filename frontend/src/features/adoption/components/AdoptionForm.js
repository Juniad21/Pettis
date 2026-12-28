// Form to list a pet for adoption.
// Feature: Pet Adoption.
// FLOW: input -> form state -> submit -> onSubmit (NewAdoptionPage.js: POST, EditAdoptionPage.js: PUT) -> AdoptionController
//       -> AdoptionService -> table adoption_listings.
// MODIFY: a new input has 4 places: fromListing (both objects), validate (if it has a rule), the payload in submit, the JSX.
'use client';

import { useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { ADOPTION_NOTICE, GENDERS, SIZES, SPECIES, guessSpecies } from '@/lib/careFormat';
import { PHOTO_ACCEPT, PHOTO_HINT, photoProblem, speciesEmoji } from '@/lib/media';
import { Disclaimer, FieldError } from '@/components/ui/CareUi';
import Button from '@/components/ui/Button';
import Emoji from '@/components/ui/Emoji';
import OptionCards from '@/components/ui/OptionCards';
import SafeImage from '@/components/ui/SafeImage';

const MAX_PHOTOS = 5;

function fromListing(l) {
  if (!l) {
    return {
      petId: '',
      name: '',
      species: '',
      breed: '',
      // MODIFY: 1a. empty value for a new listing:  color: '',
      ageMonths: '',
      gender: 'UNKNOWN',
      size: '',
      vaccinated: false,
      neutered: false,
      description: '',
      city: '',
      area: '',
      reason: '',
      photoUrls: [],
      status: 'AVAILABLE',
    };
  }
  return {
    petId: l.petId ? String(l.petId) : '',
    name: l.name || '',
    species: l.species || '',
    breed: l.breed || '',
    // MODIFY: 1b. saved value when editing:  color: l.color || '',
    ageMonths: l.ageMonths ?? '',
    gender: l.gender || 'UNKNOWN',
    size: l.size || '',
    vaccinated: !!l.vaccinated,
    neutered: !!l.neutered,
    description: l.description || '',
    city: l.city || '',
    area: l.area || '',
    reason: l.reason || '',
    photoUrls: l.photoUrls || [],
    status: l.status,
  };
}

/**
 * Create and edit form for adoption listings. Photos are uploaded one by one to /api/adoption/photo and sent as
 * photoUrls. onSubmit(payload) must return a promise; its ApiError fieldErrors are shown under the inputs.
 */
export default function AdoptionForm({ initial, onSubmit, submitLabel, editing = false }) {
  const [form, setForm] = useState(() => fromListing(initial));
  const [pets, setPets] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [previews, setPreviews] = useState([]); // pictures shown while they are still uploading
  const fileRef = useRef(null);

  useEffect(() => {
    api('/api/pets')
      .then(setPets)
      .catch(() => setPets([]));
  }, []);

  // set('name') is for inputs, pick('species') is for OptionCards
  const set = (key) => (e) => {
    const value = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
    setForm((f) => ({ ...f, [key]: value }));
  };

  const pick = (key) => (value) => setForm((f) => ({ ...f, [key]: value }));

  // Fills the form from one of the user's own pets
  function prefill(petId) {
    const pet = (pets || []).find((p) => String(p.id) === petId);
    if (!pet) {
      setForm((f) => ({ ...f, petId: '' }));
      return;
    }
    setForm((f) => {
      const photos = [...f.photoUrls];
      if (pet.photoUrl && !photos.includes(pet.photoUrl) && photos.length < MAX_PHOTOS) photos.unshift(pet.photoUrl);
      return {
        ...f,
        petId,
        name: pet.name || f.name,
        species: guessSpecies(pet.species),
        breed: pet.breed || f.breed,
        ageMonths: pet.ageYears != null ? String(pet.ageYears * 12) : f.ageMonths,
        description: f.description || (pet.careNotes ? pet.careNotes.slice(0, 2000) : ''),
        photoUrls: photos,
      };
    });
  }

  // Each photo is sent at once to /api/adoption/photo; only the addresses are kept in the form
  async function upload(e) {
    const files = Array.from(e.target.files || []);
    e.target.value = '';
    if (!files.length) return;
    const room = MAX_PHOTOS - form.photoUrls.length;
    if (room <= 0) {
      setFieldErrors((fe) => ({ ...fe, photoUrls: `Add at most ${MAX_PHOTOS} photos` }));
      return;
    }
    const chosen = files.slice(0, room);
    const problem = chosen.map(photoProblem).find(Boolean);
    if (problem) {
      setFieldErrors((fe) => ({ ...fe, photoUrls: problem }));
      return;
    }
    setUploading(true);
    setFieldErrors((fe) => ({ ...fe, photoUrls: undefined }));
    const shown = chosen.map((file) => URL.createObjectURL(file));
    setPreviews(shown);
    try {
      for (const file of chosen) {
        const fd = new FormData();
        fd.append('file', file);
        const { url } = await api('/api/adoption/photo', { method: 'POST', body: fd });
        setForm((f) => ({ ...f, photoUrls: [...f.photoUrls, url].slice(0, MAX_PHOTOS) }));
        setPreviews((list) => list.slice(1));
      }
      if (files.length > room) {
        setFieldErrors((fe) => ({ ...fe, photoUrls: `Only ${MAX_PHOTOS} photos are kept` }));
      }
    } catch (err) {
      setFieldErrors((fe) => ({ ...fe, photoUrls: err.message }));
    } finally {
      setUploading(false);
      setPreviews([]);
      shown.forEach((url) => URL.revokeObjectURL(url));
    }
  }

  function removePhoto(url) {
    setForm((f) => ({ ...f, photoUrls: f.photoUrls.filter((u) => u !== url) }));
  }

  function validate() {
    const errors = {};
    if (!form.name.trim()) errors.name = 'Name is required';
    if (!form.species) errors.species = 'Please choose a species';
    const d = form.description.trim();
    if (d.length < 20) errors.description = 'Describe the pet in at least 20 characters';
    if (d.length > 2000) errors.description = 'Description must be at most 2000 characters';
    // MODIFY: 2. check before sending:  if (form.color.length > 40) errors.color = 'Colour is too long';
    if (!form.city.trim()) errors.city = 'City is required';
    if (form.ageMonths !== '' && (Number(form.ageMonths) < 0 || Number(form.ageMonths) > 600)) {
      errors.ageMonths = 'Age must be between 0 and 600 months';
    }
    return errors;
  }

  async function submit(e) {
    e.preventDefault();
    setError('');
    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length) return;
    setSubmitting(true);
    try {
      await onSubmit({
        petId: form.petId ? Number(form.petId) : null,
        name: form.name.trim(),
        species: form.species,
        breed: form.breed.trim() || null,
        // MODIFY: 3. send it, same name as in ListingRequest:  color: form.color.trim() || null,
        ageMonths: form.ageMonths === '' ? null : Number(form.ageMonths),
        gender: form.gender || null,
        size: form.size || null,
        vaccinated: form.vaccinated,
        neutered: form.neutered,
        description: form.description.trim(),
        city: form.city.trim(),
        area: form.area.trim() || null,
        reason: form.reason.trim() || null,
        photoUrls: form.photoUrls,
        status: editing && (form.status === 'AVAILABLE' || form.status === 'PENDING') ? form.status : null,
      });
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSubmitting(false);
    }
  }

  const fe = fieldErrors;

  return (
    <form onSubmit={submit} className="space-y-6" noValidate>
      <Disclaimer>
        <strong>Responsible adoption:</strong> {ADOPTION_NOTICE.join(' ')}
      </Disclaimer>

      {pets && pets.length > 0 && (
        <div className="card p-4">
          <OptionCards
            legend="Is it one of your pets?"
            hint="Pick your pet and we fill in the details for you."
            compact
            options={[
              { value: '', label: 'Another pet', icon: 'paw' },
              ...pets.map((p) => ({ value: String(p.id), label: p.name, hint: p.species, icon: speciesEmoji(p.species) })),
            ]}
            value={String(form.petId ?? '')}
            onChange={prefill}
            error={fe.petId}
          />
        </div>
      )}

      <section className="card grid gap-4 p-6 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="a-name">Name</label>
          <input id="a-name" className="input" maxLength={60} value={form.name} onChange={set('name')} />
          <FieldError errors={fe} name="name" />
        </div>
        {/* MODIFY: 4. the input itself:
            <div>
              <label className="label" htmlFor="a-color">Colour (optional)</label>
              <input id="a-color" className="input" maxLength={40} value={form.color} onChange={set('color')} />
              <FieldError errors={fe} name="color" />
            </div> */}
        <div className="sm:col-span-2">
          <OptionCards legend="What animal is it?" options={SPECIES} value={form.species} onChange={pick('species')} columns={5} compact error={fe.species} />
        </div>
        <div>
          <label className="label" htmlFor="a-breed">Breed (optional)</label>
          <input id="a-breed" className="input" maxLength={60} value={form.breed} onChange={set('breed')} />
          <FieldError errors={fe} name="breed" />
        </div>
        <div>
          <label className="label" htmlFor="a-age">Age in months (optional)</label>
          <input id="a-age" type="number" min={0} max={600} className="input" value={form.ageMonths} onChange={set('ageMonths')} />
          <FieldError errors={fe} name="ageMonths" />
        </div>
        <div className="sm:col-span-2">
          <OptionCards legend="Male or female?" options={GENDERS} value={form.gender} onChange={pick('gender')} columns={3} compact error={fe.gender} />
        </div>
        <div className="sm:col-span-2">
          <OptionCards
            legend="How big is it? (optional)"
            options={[{ value: '', label: 'Not sure' }, ...SIZES]}
            value={form.size}
            onChange={pick('size')}
            columns={4}
            compact
            error={fe.size}
          />
        </div>
        <div className="sm:col-span-2">
          <OptionCards
            legend="What has been done already?"
            options={[
              { value: 'vaccinated', label: 'Vaccinated', icon: 'syringe' },
              { value: 'neutered', label: 'Neutered or spayed', icon: 'scissors' },
            ]}
            value={['vaccinated', 'neutered'].filter((k) => form[k])}
            onChange={(list) => setForm((f) => ({ ...f, vaccinated: list.includes('vaccinated'), neutered: list.includes('neutered') }))}
            columns={2}
            multiple
            compact
          />
        </div>
        <div>
          <label className="label" htmlFor="a-city">City</label>
          <input id="a-city" className="input" maxLength={80} value={form.city} onChange={set('city')} placeholder="Dhaka" />
          <FieldError errors={fe} name="city" />
        </div>
        <div>
          <label className="label" htmlFor="a-area">Area (optional)</label>
          <input id="a-area" className="input" maxLength={120} value={form.area} onChange={set('area')} placeholder="Dhanmondi" />
          <FieldError errors={fe} name="area" />
        </div>
        <div className="sm:col-span-2">
          <label className="label" htmlFor="a-desc">Description</label>
          <textarea
            id="a-desc"
            className="input min-h-[8rem]"
            maxLength={2000}
            value={form.description}
            onChange={set('description')}
            placeholder="Personality, habits, health, what kind of home would suit them..."
          />
          <div className="flex justify-between">
            <FieldError errors={fe} name="description" />
            <span className="ml-auto mt-1 text-sm text-slate-600">{form.description.length}/2000</span>
          </div>
        </div>
        <div className="sm:col-span-2">
          <label className="label" htmlFor="a-reason">Reason for rehoming (optional)</label>
          <input id="a-reason" className="input" maxLength={300} value={form.reason} onChange={set('reason')} />
          <FieldError errors={fe} name="reason" />
        </div>
        {editing && (
          <div className="sm:col-span-2">
            <OptionCards
              legend="Who can see it?"
              options={[
                { value: 'AVAILABLE', label: 'Available', hint: 'People can send requests', icon: 'check' },
                { value: 'PENDING', label: 'On hold', hint: 'You are talking to someone', icon: 'pause' },
                ...(initial?.status === 'WITHDRAWN' ? [{ value: 'WITHDRAWN', label: 'Hidden', hint: 'Nobody sees it', icon: 'lock' }] : []),
              ]}
              value={form.status}
              onChange={pick('status')}
              columns={3}
              error={fe.status}
            />
          </div>
        )}
      </section>

      <section className="card space-y-3 p-6">
        <div className="flex items-center justify-between">
          <h2 className="font-bold text-brand-900">
            Photos <span className="text-sm font-normal text-slate-600">({form.photoUrls.length}/{MAX_PHOTOS})</span>
          </h2>
          <button
            type="button"
            className="btn-outline"
            disabled={uploading || form.photoUrls.length >= MAX_PHOTOS}
            onClick={() => fileRef.current?.click()}
          >
            <Emoji name="camera" size={18} decorative />
            {uploading ? 'Uploading' : 'Add photos'}
          </button>
          <input ref={fileRef} type="file" multiple accept={PHOTO_ACCEPT} aria-label="Photos" className="hidden" onChange={upload} />
        </div>
        <p className="text-sm text-slate-600">Pets with photos find a home much faster. {PHOTO_HINT}</p>
        {form.photoUrls.length + previews.length > 0 && (
          <ul className="grid grid-cols-3 gap-3 sm:grid-cols-5">
            {form.photoUrls.map((url, i) => (
              <li key={url} className="relative">
                <SafeImage src={url} alt={`Photo ${i + 1}`} className="aspect-square w-full rounded-2xl" fallbackEmoji="paw" />
                {i === 0 && <span className="badge absolute left-1 top-1 bg-white/90 text-slate-700">Cover</span>}
                <button
                  type="button"
                  onClick={() => removePhoto(url)}
                  className="absolute right-1 top-1 flex h-11 w-11 items-center justify-center rounded-full bg-black/70 text-white hover:bg-black"
                  aria-label={`Remove photo ${i + 1}`}
                >
                  &times;
                </button>
              </li>
            ))}
            {previews.map((url) => (
              <li key={url} className="relative opacity-60" aria-label="Uploading">
                <SafeImage src={url} alt="" className="aspect-square w-full rounded-2xl" fallbackEmoji="paw" />
              </li>
            ))}
          </ul>
        )}
        <FieldError errors={fe} name="photoUrls" />
      </section>

      {error && !Object.keys(fieldErrors).filter((k) => fieldErrors[k]).length && (
        <p role="alert" className="rounded-xl bg-danger-50 px-4 py-3 font-medium text-danger-700">{error}</p>
      )}
      <Button type="submit" variant="accent" icon="check" loading={submitting} disabled={uploading}>
        {submitLabel}
      </Button>
    </form>
  );
}
