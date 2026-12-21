'use client';

import { cloneElement, isValidElement, useId } from 'react';

/** A label, the input, a hint and the error message, connected for screen readers. Wrap exactly one input. */
export default function Field({ label, hint, error, required, children, className = '' }) {
  const id = useId();
  const note = error || hint ? `${id}-note` : undefined;
  return (
    <div className={className}>
      <label htmlFor={id} className="label">
        {label}
        {required && <span className="text-danger-700"> *</span>}
      </label>
      {isValidElement(children)
        ? cloneElement(children, { id, 'aria-describedby': note, 'aria-invalid': error ? true : undefined, required })
        : children}
      {error ? (
        <p id={note} className="field-error">
          {error}
        </p>
      ) : (
        hint && (
          <p id={note} className="hint">
            {hint}
          </p>
        )
      )}
    </div>
  );
}
