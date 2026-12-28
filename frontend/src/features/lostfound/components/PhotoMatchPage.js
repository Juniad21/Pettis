// Found a pet: compare one photo with the pets reported lost.
// Feature: Lost and Found.
// FLOW: photo and details -> POST /api/lost-found/match (FormData) -> PetMatchService.match -> cards with a score.
//       "Notify the owner" -> POST /api/lost-found/match/{lostPostId}/notify.
'use client';

import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { photoProblem } from '@/lib/media';
import { SPECIES_CARDS, getCurrentPosition } from '@/features/lostfound/utils/lostFoundFormat';
import { MatchNotice, PhotoPair, ReasonChips, ScoreRing } from '@/features/lostfound/components/PhotoMatchParts';
import Button from '@/components/ui/Button';
import DateTimeBadge from '@/components/ui/DateTimeBadge';
import Emoji from '@/components/ui/Emoji';
import EmptyState from '@/components/ui/EmptyState';
import Field from '@/components/ui/Field';
import FieldError from '@/components/ui/FieldError';
import Modal from '@/components/ui/Modal';
import OptionCards from '@/components/ui/OptionCards';
import PageHeader from '@/components/ui/PageHeader';
import SafeImage from '@/components/ui/SafeImage';

const STEPS = ['Photo', 'Details', 'Results'];
const MAX_COLORS = 3;
const toOptions = (names) => names.map((name) => ({ value: name, label: name.charAt(0) + name.slice(1).toLowerCase() }));
const COLOR_CARDS = [
  ...toOptions(['BLACK', 'WHITE', 'BROWN', 'TAN', 'CREAM', 'GOLD', 'ORANGE', 'GREY', 'BLUE', 'RED', 'SILVER']),
  { value: 'MIXED', label: 'Other or mixed' },
];
const PATTERN_CARDS = [
  ...toOptions(['SOLID', 'TABBY', 'SPOTTED', 'PATCHED', 'BRINDLE', 'TUXEDO', 'STRIPED']),
  { value: '', label: 'Not sure' },
];

export default function PhotoMatchPage() {
  const [step, setStep] = useState(1);
  const [photo, setPhoto] = useState(null);
  const [preview, setPreview] = useState('');
  const [species, setSpecies] = useState('');
  const [coords, setCoords] = useState(null);
  const [locating, setLocating] = useState(false);
  const [area, setArea] = useState('');
  const [colors, setColors] = useState([]);
  const [pattern, setPattern] = useState('');
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [chosen, setChosen] = useState(null); // the match whose owner will be told
  const [told, setTold] = useState([]); // report ids whose owner was told

  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview);
  }, [preview]);

  function takePhoto(e) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const problem = photoProblem(file);
    setFieldErrors(problem ? { photo: problem } : {});
    if (problem) return;
    setPhoto(file);
    setPreview(URL.createObjectURL(file));
    setResult(null);
    setTold([]);
  }

  async function locate() {
    setLocating(true);
    setFieldErrors({});
    try {
      setCoords(await getCurrentPosition());
    } catch (e) {
      setFieldErrors({ latitude: e.message });
    } finally {
      setLocating(false);
    }
  }

  async function search() {
    setStep(3);
    setLoading(true);
    setError('');
    setFieldErrors({});
    const data = new FormData();
    data.append('photo', photo);
    if (species) data.append('speciesHint', species);
    if (coords) {
      data.append('latitude', coords.lat);
      data.append('longitude', coords.lng);
    }
    if (area.trim()) data.append('area', area.trim());
    colors.forEach((c) => data.append('colors', c));
    if (pattern) data.append('pattern', pattern);
    try {
      setResult(await api('/api/lost-found/match', { method: 'POST', body: data, success: '' }));
    } catch (e) {
      const problems = { ...e.fieldErrors, photo: e.fieldErrors?.photo || e.fieldErrors?.file };
      setFieldErrors(problems);
      setError(e.message);
      if (problems.photo) setStep(1);
      else if (problems.area || problems.speciesHint || problems.latitude || problems.longitude) setStep(2);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="space-y-6 pb-20">
      <PageHeader icon="camera" tone="orange" title="Match by photo" subtitle="Add one photo of the pet you found. We compare it with pets reported lost." />

      <ol className="grid grid-cols-3 gap-2" aria-label="Steps">
        {STEPS.map((name, i) => (
          <li
            key={name}
            aria-current={step === i + 1 ? 'step' : undefined}
            className={`rounded-2xl px-3 py-2 text-center text-sm font-bold ${step >= i + 1 ? 'bg-brand-700 text-white' : 'bg-slate-100 text-slate-600'}`}
          >
            {i + 1}. {name}
          </li>
        ))}
      </ol>

      {step === 1 && (
        <section className="card space-y-4 p-5">
          <h2 className="section-title">Add a photo</h2>
          <p className="text-base text-slate-700">Clear photo of the face and body, good light</p>
          {preview && <SafeImage src={preview} alt="The pet you found" fit="contain" className="h-72 w-full rounded-2xl" />}
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Take a photo">
              <input type="file" accept="image/*" capture="environment" onChange={takePhoto} className="input" />
            </Field>
            <Field label="Or choose one from your device" hint="JPG, PNG or WEBP, up to 8 MB.">
              <input type="file" accept="image/*" onChange={takePhoto} className="input" />
            </Field>
          </div>
          <FieldError message={fieldErrors.photo} />
          <Button onClick={() => setStep(2)} disabled={!photo}>
            Next
          </Button>
        </section>
      )}

      {step === 2 && (
        <form
          className="card space-y-5 p-5"
          onSubmit={(e) => {
            e.preventDefault();
            search();
          }}
        >
          <h2 className="section-title">A few details (optional)</h2>
          <OptionCards
            legend="Which animal?"
            options={[...SPECIES_CARDS, { value: '', label: 'Not sure', icon: 'question' }]}
            value={species}
            onChange={setSpecies}
            error={fieldErrors.speciesHint}
          />
          <div>
            <Button variant="secondary" size="md" icon="pin" loading={locating} onClick={locate}>
              {coords ? 'Location added' : 'Use my location'}
            </Button>
            <p className="hint">Only used to see how close the lost pet was. We keep it to about 1 km.</p>
            <FieldError message={fieldErrors.latitude || fieldErrors.longitude} />
          </div>
          <Field label="Nearby area" hint="An area, not an exact address." error={fieldErrors.area}>
            <input className="input" maxLength={100} placeholder="Dhanmondi, near the lake" value={area} onChange={(e) => setArea(e.target.value)} />
          </Field>
          <div className="flex flex-wrap gap-3">
            <Button variant="secondary" onClick={() => setStep(1)}>
              Back
            </Button>
            <Button type="submit" variant="accent" icon="search">
              Find matches
            </Button>
          </div>
        </form>
      )}

      {step === 3 && (
        <section className="space-y-5" aria-live="polite" aria-busy={loading}>
          {loading && (
            <div className="card flex flex-col items-center gap-4 p-8 text-center">
              <SafeImage src={preview} alt="The pet you found" className="h-40 w-40 animate-pulse rounded-3xl" />
              <p className="text-xl font-extrabold text-brand-900">Looking at the photo...</p>
              <p className="text-base text-slate-600">This can take a few seconds.</p>
            </div>
          )}

          {!loading && error && <p role="alert" className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

          {!loading && result && (
            <>
              <MatchNotice />
              {result.message && <p className="rounded-2xl bg-sun-50 px-4 py-3 text-base font-semibold text-sun-700">{result.message}</p>}
              {result.analysisMode === 'TEXT_ONLY' && (
                <div className="card space-y-5 p-5">
                  <OptionCards legend="Which animal?" required options={SPECIES_CARDS} value={species} onChange={setSpecies} />
                  <OptionCards
                    legend="Colours"
                    required
                    multiple
                    compact
                    columns={4}
                    hint={`Choose up to ${MAX_COLORS}.`}
                    error={fieldErrors.colors}
                    options={COLOR_CARDS}
                    value={colors}
                    onChange={(list) => setColors(list.slice(0, MAX_COLORS))}
                  />
                  <OptionCards legend="Pattern" compact columns={4} options={PATTERN_CARDS} value={pattern} onChange={setPattern} />
                  <Button variant="accent" icon="search" disabled={!species || colors.length === 0} onClick={search}>
                    Search again
                  </Button>
                </div>
              )}

              {result.matches.map((m) => (
                <article key={m.lostPostId} className="card space-y-4 p-5">
                  <div className="grid items-center gap-5 sm:grid-cols-[minmax(0,1fr)_auto]">
                    <PhotoPair left={{ src: preview, caption: 'Your photo' }} right={{ src: m.photoUrl, caption: m.petName }} />
                    <ScoreRing score={m.score} label={m.label} />
                  </div>
                  <ReasonChips reasons={m.reasons} />
                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-700">
                    <span className="w-24 shrink-0 font-semibold">Reported on</span>
                    <DateTimeBadge value={m.reportedAt} column dateOnly />
                    <span className="inline-flex items-center gap-1.5">
                      <Emoji name="pin" decorative /> Last seen: {m.lastSeenArea}
                    </span>
                  </div>
                  {told.includes(m.lostPostId) ? (
                    <p className="font-bold text-brand-700">The owner was told. You get a notification when they confirm.</p>
                  ) : (
                    <Button variant="accent" icon="bell" onClick={() => setChosen(m)}>
                      This might be my find: notify the owner
                    </Button>
                  )}
                </article>
              ))}

              {result.matches.length === 0 && result.analysisMode === 'AI' && (
                <EmptyState icon="search" title="No close match yet" actionLabel="Post a found pet report" actionHref="/lost-found/new?type=FOUND" actionIcon="megaphone">
                  Nobody has reported a lost pet that looks like this one. Post a report, so the owner can find you.
                </EmptyState>
              )}
              {result.matches.length === 0 && result.analysisMode === 'TEXT_ONLY' && colors.length > 0 && (
                <p className="text-base text-slate-700">No close match yet. Try another colour, or a clearer photo.</p>
              )}
            </>
          )}

          {!loading && (
            <div className="flex flex-wrap gap-3">
              <Button variant="secondary" onClick={() => setStep(1)}>
                Use another photo
              </Button>
              {error && <Button onClick={search}>Try again</Button>}
            </div>
          )}
        </section>
      )}

      {chosen && (
        <NotifyModal
          match={chosen}
          photoUrl={result.photoUrl}
          area={area.trim()}
          onClose={() => setChosen(null)}
          onSent={() => {
            setTold((ids) => [...ids, chosen.lostPostId]);
            setChosen(null);
          }}
        />
      )}
    </div>
  );
}

/** Asks for an optional note, then tells the owner. */
function NotifyModal({ match, photoUrl, area, onClose, onSent }) {
  const [note, setNote] = useState('');
  const [sending, setSending] = useState(false);
  const [error, setError] = useState('');
  const [noteError, setNoteError] = useState('');

  async function send(e) {
    e.preventDefault();
    setSending(true);
    setError('');
    setNoteError('');
    try {
      await api(`/api/lost-found/match/${match.lostPostId}/notify`, {
        method: 'POST',
        body: { finderNote: note.trim() || null, photoUrl, score: match.score, reasons: match.reasons, area: area || null },
        success: 'Thank you. The owner was told',
      });
      onSent();
    } catch (err) {
      setNoteError(err.fieldErrors?.finderNote || '');
      setError(err.fieldErrors?.finderNote ? '' : err.message);
      setSending(false);
    }
  }

  return (
    <Modal open title="Notify the owner" icon="bell" onClose={onClose}>
      <form onSubmit={send} className="space-y-4">
        <p>The owner sees your photo, the nearby area and your note. They do not see your name, phone or email.</p>
        <Field label="Note for the owner (optional)" hint="For example: she is safe with me and eating well." error={noteError}>
          <textarea className="input min-h-[96px]" maxLength={300} value={note} onChange={(e) => setNote(e.target.value)} />
        </Field>
        <FieldError message={error} />
        <Button type="submit" variant="accent" full loading={sending}>
          Notify the owner
        </Button>
      </form>
    </Modal>
  );
}
