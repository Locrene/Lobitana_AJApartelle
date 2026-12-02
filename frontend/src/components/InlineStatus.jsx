import Icon from './Icon';

/**
 * A short success message beside a form's submit button. The region is always rendered, so screen readers
 * announce new text politely; it shows until the page clears it at the next action.
 */
export default function InlineStatus({ children }) {
  return (
    <p className="inline-status" role="status" aria-live="polite">
      {children ? <><Icon name="check" /><span>{children}</span></> : null}
    </p>
  );
}
