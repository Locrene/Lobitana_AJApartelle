import { useState } from 'react';
import FormField from '../components/FormField';
import { newRequestId, paymentService } from '../services/bookingService';
import { validatePayment } from '../services/validation';
import InlineStatus from '../components/InlineStatus';

/**
 * Record a cash or GCash payment (FR-027) on one form: amount (filled in with the balance), method, and the
 * GCash reference number when paid by GCash (Q8). One request id per filled-in form, so a double tap saves once.
 */
export default function PaymentForm({ booking, submitLabel = 'Save payment', onSaved, disabled, savedMessage, secondary = false }) {
  const suggested = Number(booking.balance) > 0 ? String(booking.balance) : '';
  const [form, setForm] = useState({ amount: suggested, method: 'CASH', gcashReference: '' });
  const [requestId, setRequestId] = useState(newRequestId);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage('');
    const errs = validatePayment(form);
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
      const result = await paymentService.record(booking.id, {
        amount: form.amount.trim(),
        method: form.method,
        gcashReference: form.method === 'GCASH' ? form.gcashReference.replace(/\s+/g, '') : null,
        clientRequestId: requestId,
      });
      setRequestId(newRequestId());
      setForm({ amount: '', method: 'CASH', gcashReference: '' });
      await onSaved?.(result);
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="pay-form" onSubmit={onSubmit} noValidate aria-label="Record payment">
      {message && <p className="alert">{message}</p>}
      <FormField label="Amount received (PHP)" name="amount" inputMode="decimal" value={form.amount} onChange={onChange} error={errors.amount} />
      <fieldset className="choices">
        <legend>Paid by</legend>
        <label className="choice"><input type="radio" name="method" value="CASH" checked={form.method === 'CASH'} onChange={onChange} /> Cash</label>
        <label className="choice"><input type="radio" name="method" value="GCASH" checked={form.method === 'GCASH'} onChange={onChange} /> GCash</label>
        {errors.method && <small className="error">{errors.method}</small>}
      </fieldset>
      {form.method === 'GCASH' && (
        <FormField label="GCash reference number" name="gcashReference" value={form.gcashReference} onChange={onChange}
          error={errors.gcashReference} hint="From the guest's GCash receipt, for example 1009 234 567890." maxLength={40} />
      )}
      <div className="submit-row">
        <button type="submit" className={secondary ? 'outline' : undefined} disabled={busy || disabled}>{busy ? 'Saving...' : submitLabel}</button>
        <InlineStatus>{savedMessage}</InlineStatus>
      </div>
    </form>
  );
}
