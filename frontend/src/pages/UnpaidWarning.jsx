import { peso } from '../services/format';
import PaymentForm from './PaymentForm';

/**
 * FR-024: shown when check-out stops on an unpaid balance. Staff record the payment and check out in one step
 * (tap Check out, then "Save payment and check out"), or check out anyway after confirming, or go back.
 */
export default function UnpaidWarning({ unpaid, onPaid, onContinue, onDismiss, busy }) {
  if (!unpaid) return null;
  const { booking, balance } = unpaid;
  return (
    <div className="unpaid" role="alert">
      <strong>Unpaid balance: {peso(balance)}</strong>
      <p>{booking.guestName} (room {booking.roomNumber}, {booking.reference}) has not paid in full.
        Record the payment to check out, or check out anyway.</p>
      <PaymentForm key={`${booking.id}-${balance}`} booking={{ ...booking, balance }}
        submitLabel="Save payment and check out" onSaved={() => onPaid(booking)} disabled={busy} />
      <div className="actions stretch">
        <button type="button" className="danger solid" onClick={onContinue} disabled={busy}>Check out anyway</button>
        <button type="button" className="ghost" onClick={onDismiss} disabled={busy}>Not now</button>
      </div>
    </div>
  );
}
