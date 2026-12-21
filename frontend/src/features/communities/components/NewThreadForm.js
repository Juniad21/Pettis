// Form to start a discussion.
// Feature: Communities.
'use client';

import { useState } from 'react';
import { api } from '@/lib/api';
import { LIMITS, validateThreadForm } from '@/features/communities/utils/communityFormat';
import FieldError from '@/components/ui/FieldError';

/** "Start a discussion" for members. onCreated(thread) after a successful save. */
export default function NewThreadForm({ communityId, onCreated, onCancel }) {
  const [form, setForm] = useState({ title: '', body: '' });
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
    const problems = validateThreadForm(form);
    if (Object.keys(problems).length > 0) {
      setFieldErrors(problems);
      return;
    }
    setSaving(true);
    try {
      const created = await api(`/api/communities/${communityId}/threads`, {
        method: 'POST',
        body: { title: form.title.trim(), body: form.body.trim() },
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
        <label htmlFor="thread-title" className="label">
          Title
        </label>
        <input
          id="thread-title"
          className="input"
          value={form.title}
          onChange={set('title')}
          maxLength={LIMITS.threadTitle}
          placeholder="What do you want to talk about?"
          aria-invalid={Boolean(fieldErrors.title)}
        />
        <FieldError message={fieldErrors.title} />
      </div>
      <div>
        <label htmlFor="thread-body" className="label">
          Your post
        </label>
        <textarea
          id="thread-body"
          className="input resize-y"
          rows={6}
          value={form.body}
          onChange={set('body')}
          placeholder="Share details, experiences or a question for the community"
          aria-invalid={Boolean(fieldErrors.body)}
        />
        <div className="mt-1 flex justify-between gap-2">
          <FieldError message={fieldErrors.body} />
          <span
            className={`ml-auto text-sm ${form.body.length > LIMITS.threadBody ? 'font-bold text-danger-700' : 'text-slate-600'}`}
          >
            {form.body.length}/{LIMITS.threadBody}
          </span>
        </div>
      </div>
      {error && <p className="rounded-lg bg-danger-50 px-3 py-2 text-sm text-danger-700">{error}</p>}
      <div className="flex justify-end gap-2">
        <button type="button" className="btn-outline" onClick={onCancel} disabled={saving}>
          Cancel
        </button>
        <button type="submit" className="btn-primary" disabled={saving}>
          {saving ? 'Posting…' : 'Start discussion'}
        </button>
      </div>
    </form>
  );
}
