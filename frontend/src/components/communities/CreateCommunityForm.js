'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS, TOPICS, TOPIC_META, validateCommunityForm } from '@/lib/communityFormat';
import FieldError from '@/components/communities/FieldError';

/** Name, topic and description. onCreated(community) runs after a successful save. */
export default function CreateCommunityForm({ onCreated, onCancel }) {
  const [form, setForm] = useState({ name: '', topic: '', description: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const set = (key) => (e) => {
    const value = e.target.value;
    setForm((f) => ({ ...f, [key]: value }));
    setFieldErrors((errs) => (errs[key] ? { ...errs, [key]: undefined } : errs));
  };

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    const problems = validateCommunityForm(form);
    if (Object.keys(problems).length > 0) {
      setFieldErrors(problems);
      return;
    }
    setSaving(true);
    try {
      const created = await api('/api/communities', {
        method: 'POST',
        body: { name: form.name.trim(), topic: form.topic, description: form.description.trim() || null },
      });
      onCreated(created);
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
      setSaving(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-4">
      <div>
        <label htmlFor="community-name" className="label">
          Name
        </label>
        <input
          id="community-name"
          className="input"
          value={form.name}
          onChange={set('name')}
          maxLength={LIMITS.name}
          placeholder="e.g. Dhaka Cat Parents"
          aria-invalid={Boolean(fieldErrors.name)}
          aria-describedby={fieldErrors.name ? 'community-name-error' : undefined}
        />
        <FieldError id="community-name-error" message={fieldErrors.name} />
      </div>

      <fieldset>
        <legend className="label">Topic</legend>
        <div className="flex flex-wrap gap-2">
          {TOPICS.map((t) => {
            const selected = form.topic === t;
            return (
              <label
                key={t}
                className={`cursor-pointer rounded-full border px-3 py-1 text-xs font-semibold transition focus-within:ring-2 focus-within:ring-brand-500/40 ${
                  selected
                    ? 'border-brand-700 bg-brand-700 text-white'
                    : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                }`}
              >
                <input
                  type="radio"
                  name="topic"
                  value={t}
                  checked={selected}
                  onChange={set('topic')}
                  className="sr-only"
                />
                <span aria-hidden>{TOPIC_META[t].icon}</span> {TOPIC_META[t].label}
              </label>
            );
          })}
        </div>
        <FieldError message={fieldErrors.topic} />
      </fieldset>

      <div>
        <label htmlFor="community-description" className="label">
          Description <span className="font-normal text-slate-400">(optional)</span>
        </label>
        <textarea
          id="community-description"
          className="input resize-y"
          rows={4}
          value={form.description}
          onChange={set('description')}
          placeholder="What is this community about? Who should join?"
          aria-invalid={Boolean(fieldErrors.description)}
        />
        <div className="mt-1 flex justify-between gap-2">
          <FieldError message={fieldErrors.description} />
          <span
            className={`ml-auto text-[11px] ${
              form.description.length > LIMITS.description ? 'font-bold text-red-600' : 'text-slate-400'
            }`}
          >
            {form.description.length}/{LIMITS.description}
          </span>
        </div>
      </div>

      {error && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

      <div className="flex justify-end gap-2">
        <button type="button" className="btn-outline" onClick={onCancel} disabled={saving}>
          Cancel
        </button>
        <button type="submit" className="btn-primary" disabled={saving}>
          {saving ? 'Creating…' : 'Create community'}
        </button>
      </div>
    </form>
  );
}
