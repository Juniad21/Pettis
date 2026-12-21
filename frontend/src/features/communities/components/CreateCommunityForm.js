// Form to start a community.
// Feature: Communities.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS, TOPICS, TOPIC_META, validateCommunityForm } from '@/features/communities/utils/communityFormat';
import FieldError from '@/components/ui/FieldError';
import Button from '@/components/ui/Button';
import OptionCards from '@/components/ui/OptionCards';

const TOPIC_OPTIONS = TOPICS.map((t) => ({ value: t, label: TOPIC_META[t].label, icon: TOPIC_META[t].icon }));

/** Name, topic and description. onCreated(community) runs after a successful save. */
export default function CreateCommunityForm({ onCreated, onCancel }) {
  const [form, setForm] = useState({ name: '', topic: '', description: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const setValue = (key, value) => {
    setForm((f) => ({ ...f, [key]: value }));
    setFieldErrors((errs) => (errs[key] ? { ...errs, [key]: undefined } : errs));
  };
  const set = (key) => (e) => setValue(key, e.target.value);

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

      <OptionCards
        legend="What is it about?"
        required
        compact
        columns={2}
        options={TOPIC_OPTIONS}
        value={form.topic}
        onChange={(t) => setValue('topic', t)}
        error={fieldErrors.topic}
      />

      <div>
        <label htmlFor="community-description" className="label">
          Description <span className="font-normal text-slate-600">(optional)</span>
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
            className={`ml-auto text-xs ${
              form.description.length > LIMITS.description ? 'font-bold text-danger-700' : 'text-slate-600'
            }`}
          >
            {form.description.length}/{LIMITS.description}
          </span>
        </div>
      </div>

      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}

      <div className="flex justify-end gap-2">
        <button type="button" className="btn-outline" onClick={onCancel} disabled={saving}>
          Cancel
        </button>
        <Button type="submit" variant="accent" icon="people" loading={saving}>
          Create community
        </Button>
      </div>
    </form>
  );
}
