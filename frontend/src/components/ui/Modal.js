'use client';

import { useEffect, useRef, useState } from 'react';
import Button from '@/components/ui/Button';
import CloseButton from '@/components/ui/CloseButton';
import Emoji from '@/components/ui/Emoji';

/** A dialog in the middle of the screen. Esc and a click outside close it; focus stays inside and returns after. */
export default function Modal({ open, title, icon, onClose, children, footer, size = 'max-w-md' }) {
  const panelRef = useRef(null);
  // Kept in a ref: a page may pass a new function on every render, and that must not move the focus while someone types
  const closeRef = useRef(onClose);
  closeRef.current = onClose;

  useEffect(() => {
    if (!open) return undefined;
    const before = document.activeElement;
    const firstField = panelRef.current?.querySelector('input:not([tabindex="-1"]), textarea, select');
    (firstField || panelRef.current)?.focus();
    const onKey = (e) => {
      // With a confirm on top of another dialog, only the top one listens
      const dialogs = document.querySelectorAll('[data-modal]');
      if (dialogs[dialogs.length - 1] !== panelRef.current) return;
      if (e.key === 'Escape') closeRef.current();
      if (e.key !== 'Tab') return;
      const items = panelRef.current.querySelectorAll(
        'a[href],button:not([disabled]),input:not([tabindex="-1"]),select,textarea,[tabindex="0"]',
      );
      if (!items?.length) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (e.shiftKey && (document.activeElement === first || document.activeElement === panelRef.current)) {
        e.preventDefault();
        last.focus();
      } else if (!e.shiftKey && document.activeElement === last) {
        e.preventDefault();
        first.focus();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      before?.focus?.();
    };
  }, [open]);

  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-[60] flex animate-fade items-end justify-center bg-slate-900/50 p-3 sm:items-center"
      onMouseDown={(e) => e.target === e.currentTarget && onClose()}
    >
      <div
        ref={panelRef}
        data-modal
        role="dialog"
        aria-modal="true"
        aria-label={title}
        tabIndex={-1}
        className={`max-h-[90vh] w-full ${size} animate-rise overflow-y-auto rounded-2xl bg-white p-6 shadow-lift focus-visible:ring-0`}
      >
        <div className="flex items-start justify-between gap-3">
          <h2 className="flex min-h-[44px] min-w-0 items-center gap-3 break-words text-xl font-extrabold text-brand-900">
            {icon && <Emoji name={icon} size={28} decorative />}
            {title}
          </h2>
          <CloseButton label="Close dialog" onClick={onClose} className="-mr-2" />
        </div>
        <div className="mt-3 text-base text-slate-700">{children}</div>
        {footer && <div className="mt-6 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">{footer}</div>}
      </div>
    </div>
  );
}

const CONFIRM_EVENT = 'pettis:confirm';

/**
 * Asks "are you sure?" and waits for the answer: if (!(await confirmAction('Delete this post?'))) return;
 * Takes a text, or { title, message, confirmLabel, cancelLabel, danger }.
 */
export function confirmAction(options) {
  const request = typeof options === 'string' ? { message: options } : options;
  return new Promise((resolve) => {
    window.dispatchEvent(new CustomEvent(CONFIRM_EVENT, { detail: { ...request, resolve } }));
  });
}

/** Shows the confirm dialog. Placed once, in the root layout. */
export function ConfirmHost() {
  const [request, setRequest] = useState(null);

  useEffect(() => {
    const onAsk = (e) => setRequest(e.detail);
    window.addEventListener(CONFIRM_EVENT, onAsk);
    return () => window.removeEventListener(CONFIRM_EVENT, onAsk);
  }, []);

  function answer(value) {
    request?.resolve(value);
    setRequest(null);
  }

  const risky = request?.danger ?? /delete|remove|cancel|withdraw|leave|clear|decline|end |empty/i.test(request?.message || '');
  return (
    <Modal
      open={Boolean(request)}
      title={request?.title || 'Are you sure?'}
      icon={risky ? 'warning' : 'question'}
      onClose={() => answer(false)}
      footer={
        <>
          <Button variant="secondary" size="md" onClick={() => answer(false)}>
            {request?.cancelLabel || 'No, go back'}
          </Button>
          <Button variant={risky ? 'danger' : 'primary'} size="md" onClick={() => answer(true)}>
            {request?.confirmLabel || 'Yes, continue'}
          </Button>
        </>
      }
    >
      <p>{request?.message}</p>
    </Modal>
  );
}
