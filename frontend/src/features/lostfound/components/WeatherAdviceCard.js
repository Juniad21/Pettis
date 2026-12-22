// Says if now is a good time to search.
// Feature: Lost and Found.
'use client';

import Spinner from '@/components/ui/Spinner';
import { LEVEL_STYLES, formatWindow } from '@/features/lostfound/utils/lostFoundFormat';
import Emoji from '@/components/ui/Emoji';

/**
 * "Search conditions" from Open-Meteo. Presentational: the page fetches the advice and passes it in.
 * A missing or failed forecast never blocks the page: it shows a friendly note instead.
 */
export default function WeatherAdviceCard({ advice, loading = false, error = '', compact = false }) {
  return (
    <section className={compact ? 'rounded-xl border border-slate-100 bg-white p-4' : 'card p-5'}>
      <div className="flex items-start justify-between gap-2">
        <div>
          <h2 className="text-base font-extrabold text-brand-900">Search conditions</h2>
          <p className="text-sm text-slate-600">Is now a good time to go out and look?</p>
        </div>
        <span className="text-2xl" aria-hidden>
          <Emoji name="sun-rain" decorative />
        </span>
      </div>

      {loading ? (
        <Spinner />
      ) : error || !advice ? (
        <Unavailable message={error || 'Weather is not available right now.'} />
      ) : !advice.available ? (
        <Unavailable message={advice.message} />
      ) : (
        <Advice advice={advice} />
      )}

      <p className="mt-3 text-sm text-slate-600">
        <a href="https://open-meteo.com/" target="_blank" rel="noreferrer" className="hover:underline">
          {advice?.attribution || 'Weather data by Open-Meteo.com'}
        </a>
      </p>
    </section>
  );
}

function Unavailable({ message }) {
  return (
    <div className="mt-3 rounded-xl bg-slate-50 p-3 text-sm text-slate-600">
      <p>{message || 'Weather is not available right now.'}</p>
      <p className="mt-1 text-sm text-slate-600">
        You can still search: go in daylight, bring water, a recent photo and treats, and tell someone where you are going.
      </p>
    </div>
  );
}

function Advice({ advice }) {
  const level = LEVEL_STYLES[advice.level] || LEVEL_STYLES.CAUTION;
  const bestWindow = formatWindow(advice.bestWindowStart, advice.bestWindowEnd);
  const windowLevel = LEVEL_STYLES[advice.bestWindowLevel];

  return (
    <div className="mt-3 space-y-3">
      <div className={`rounded-xl border p-3 ${level.box}`}>
        <div className="flex flex-wrap items-center gap-2">
          <span className={`badge ${level.className}`}>{advice.level}</span>
          <span className="text-sm font-bold text-slate-800">{level.label}</span>
        </div>
        <div className="mt-2 flex flex-wrap items-end gap-x-4 gap-y-1">
          {advice.temperatureC !== null && advice.temperatureC !== undefined && (
            <p className="text-3xl font-extrabold text-slate-900">{Math.round(advice.temperatureC)}°C</p>
          )}
          <div className="text-sm text-slate-600">
            <p className="font-semibold">{advice.conditions}</p>
            {advice.apparentTemperatureC !== null && advice.apparentTemperatureC !== undefined && (
              <p>Feels like {Math.round(advice.apparentTemperatureC)}°C</p>
            )}
          </div>
        </div>
        <dl className="mt-2 grid grid-cols-2 gap-2 text-sm">
          <div className="rounded-lg bg-white/70 p-2">
            <dt className="text-xs font-bold uppercase tracking-wide text-slate-600">Wind</dt>
            <dd className="font-bold text-slate-700">
              {advice.windKmh !== null && advice.windKmh !== undefined ? `${Math.round(advice.windKmh)} km/h` : '—'}
            </dd>
          </div>
          <div className="rounded-lg bg-white/70 p-2">
            <dt className="text-xs font-bold uppercase tracking-wide text-slate-600">Rain chance</dt>
            <dd className="font-bold text-slate-700">
              {advice.rainProbability !== null && advice.rainProbability !== undefined ? `${advice.rainProbability}%` : '—'}
            </dd>
          </div>
        </dl>
        {advice.placeName && <p className="mt-2 text-sm text-slate-600">Near {advice.placeName}</p>}
      </div>

      {advice.reasons?.length > 0 && (
        <ul className="space-y-1 text-sm text-slate-700">
          {advice.reasons.map((r) => (
            <li key={r} className="flex gap-2">
              <span aria-hidden>•</span>
              {r}
            </li>
          ))}
        </ul>
      )}

      {bestWindow && (
        <div className="rounded-xl border border-brand-100 bg-mint-100 p-3">
          <p className="text-xs font-bold uppercase tracking-wide text-brand-700">Best 2-hour window (next 24 h)</p>
          <p className="text-sm font-bold text-slate-800">
            {bestWindow}
            {windowLevel && <span className={`badge ml-2 ${windowLevel.className}`}>{windowLevel.short}</span>}
          </p>
          <p className="text-sm text-slate-600">Local time at the location.</p>
        </div>
      )}

      {advice.tips?.length > 0 && (
        <div>
          <p className="text-sm font-bold text-slate-700">Tips for searching</p>
          <ul className="mt-1 space-y-1 text-sm text-slate-600">
            {advice.tips.map((t) => (
              <li key={t} className="flex gap-2">
                <span aria-hidden><Emoji name="paw" decorative /></span>
                {t}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  );
}
