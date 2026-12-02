import { useEffect, useId, useRef } from 'react';
import { createRoot } from 'react-dom/client';

/**
 * In-app confirmation dialog that replaces window.confirm (same message, same outcome).
 * Accessibility: role="dialog" (role="alertdialog" when destructive), aria-modal, labelled by its title and described
 * by its message; focus starts on the safe "Cancel" button, Tab stays inside, Esc or a backdrop click = Cancel, and
 * focus returns to the button that opened it. The page behind is made inert while the dialog is open.
 */
function ConfirmDialog({ title, message, confirmLabel, cancelLabel = 'Cancel', destructive = false, onClose }) {
  const titleId = useId();
  const messageId = useId();
  const cardRef = useRef(null);
  const cancelRef = useRef(null);

  useEffect(() => {
    cancelRef.current?.focus();
    const onKey = (e) => {
      if (e.key === 'Escape') { e.preventDefault(); onClose(false); return; }
      if (e.key !== 'Tab') return;
      const buttons = [...cardRef.current.querySelectorAll('button')];
      const first = buttons[0];
      const last = buttons[buttons.length - 1];
      if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
      else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
      else if (!cardRef.current.contains(document.activeElement)) { e.preventDefault(); first.focus(); }
    };
    document.addEventListener('keydown', onKey, true);
    return () => document.removeEventListener('keydown', onKey, true);
  }, [onClose]);

  return (
    <div className="confirm-backdrop" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose(false); }}>
      <div ref={cardRef} className="confirm-card" role={destructive ? 'alertdialog' : 'dialog'} aria-modal="true"
        aria-labelledby={titleId} aria-describedby={messageId}>
        <h2 id={titleId}>{title}</h2>
        <p id={messageId}>{message}</p>
        <div className="confirm-actions">
          <button ref={cancelRef} type="button" className="ghost" onClick={() => onClose(false)}>{cancelLabel}</button>
          <button type="button" className={destructive ? 'danger solid' : undefined} onClick={() => onClose(true)}>{confirmLabel}</button>
        </div>
      </div>
    </div>
  );
}

// The control that opened the dialog, for returning focus. Safari (and scripted clicks) do not focus a clicked button,
// so the last clicked control is remembered as a fallback when nothing has focus.
let lastClicked = null;
if (typeof document !== 'undefined') {
  document.addEventListener('click', (e) => { lastClicked = e.target.closest?.('button, a, [tabindex]') || null; }, true);
}

/**
 * Opens the dialog and resolves true (confirm) or false (cancel, Esc, backdrop). Works from components and hooks alike:
 * `if (!(await askConfirm({ title, message, confirmLabel }))) return;`
 */
export function askConfirm(options) {
  return new Promise((resolve) => {
    const focused = document.activeElement;
    const trigger = focused && focused !== document.body ? focused : lastClicked;
    const app = document.getElementById('root');
    const host = document.createElement('div');
    document.body.appendChild(host);
    const root = createRoot(host);
    const previousOverflow = document.body.style.overflow;
    if (app) app.inert = true;
    document.body.style.overflow = 'hidden';
    let closed = false;
    const close = (ok) => {
      if (closed) return;
      closed = true;
      setTimeout(() => {
        root.unmount();
        host.remove();
        if (app) app.inert = false;
        document.body.style.overflow = previousOverflow;
        if (trigger && typeof trigger.focus === 'function') trigger.focus();
        resolve(ok);
      }, 0);
    };
    root.render(<ConfirmDialog {...options} onClose={close} />);
  });
}
