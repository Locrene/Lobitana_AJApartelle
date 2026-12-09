import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { paymentService, staffService } from '../services/bookingService';
import { balanceText, CALENDAR_SYNC_LABEL, formatDate, formatDateTime, owesNothing, peso, STATUS_LABEL, timeLeft } from '../services/format';
import ChangeStayForm from './ChangeStayForm';
import PaymentForm from './PaymentForm';
import UnpaidWarning from './UnpaidWarning';
import useBookingActions from './useBookingActions';

const SOURCE_LABEL = { ONLINE: 'Online request', WALK_IN: 'Walk-in', PHONE: 'Phone' };

/**
 * One booking for staff and the owner, with only the actions the server allows right now: confirm, decline,
 * check in, check out and cancel with a reason (FR-015, FR-016, FR-019, FR-022 to FR-024).
 */
export default function StaffBookingPage() {
  const { id } = useParams();
  const [booking, setBooking] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [declineReason, setDeclineReason] = useState('');
  const [cancelReason, setCancelReason] = useState('');
  const [cancelError, setCancelError] = useState('');

  const [payments, setPayments] = useState([]);
  const [paidNotice, setPaidNotice] = useState(''); // beside Save payment
  const [voidNotice, setVoidNotice] = useState(''); // a voided payment, above the payments table

  const load = useCallback(() => Promise.all([staffService.booking(id), paymentService.list(id)])
    .then(([b, p]) => { setBooking(b); setPayments(p); })
    .catch((e) => setLoadError(e.message)), [id]);
  useEffect(() => { load(); }, [load]);
  const actions = useBookingActions(load);

  const [changeNotice, setChangeNotice] = useState('');
  const onChanged = async (updated) => {
    setChangeNotice(`Saved. New total ${peso(updated.totalAmount)}, balance ${peso(updated.balance)}`);
    await load();
  };

  const onPaymentSaved = async ({ payment, booking: updated }) => {
    setVoidNotice('');
    setPaidNotice(`${peso(payment.amount)} saved. ` + (updated.paid ? 'Fully paid' : `Balance ${peso(updated.balance)}`));
    await load();
  };

  // FR-029: only the owner voids a payment, with a reason (Void, type the reason, Confirm void).
  const { user } = useAuth();
  const isOwner = user?.role === 'OWNER';
  const [voiding, setVoiding] = useState(null); // payment id being voided
  const [voidReason, setVoidReason] = useState('');
  const [voidError, setVoidError] = useState('');
  const confirmVoid = async (payment) => {
    if (!voidReason.trim()) { setVoidError('Give a reason for voiding this payment.'); return; }
    setVoidError('');
    try {
      const { booking: updated } = await paymentService.voidPayment(payment.id, voidReason.trim());
      setPaidNotice('');
      setVoidNotice(`${peso(payment.amount)} payment voided. Amount paid is now ${peso(updated.amountPaid)}; `
        + (owesNothing(updated.status) ? 'nothing is owed on this booking.' : `balance ${peso(updated.balance)}.`));
      setVoiding(null); setVoidReason('');
      await load();
    } catch (err) {
      setVoidError(err.fieldErrors?.reason || err.message);
    }
  };

  if (loadError) return <><p className="alert">{loadError}</p><Link className="text-link start" to="/staff/bookings">Back to bookings</Link></>;
  if (!booking) return <p className="loading">Loading...</p>;
  const b = booking;
  const a = b.actions;
  const busy = actions.busyId === b.id;

  const onCancel = async (e) => {
    e.preventDefault();
    if (!cancelReason.trim()) { setCancelError('Please give a reason for cancelling.'); return; }
    setCancelError('');
    if (await actions.cancel(b, cancelReason)) setCancelReason('');
  };

  // ISS-10: a booking that ended without a stay (cancelled, declined, expired) owes nothing; its balance box is neutral.
  const endedWithoutStay = owesNothing(b.status);
  const owes = !endedWithoutStay && Number(b.balance) > 0;
  const nothingToDo = !a.confirm && !a.decline && !a.checkIn && !a.checkOut && !a.cancel;
  // One main button at a time: confirm, check in or check out when allowed; otherwise Save payment when money is owed.
  const mainAction = a.confirm || a.checkIn || a.checkOut;

  return (
    <>
      <div className="page-head display">
        <div>
          <nav className="crumbs" aria-label="Back to"><Link to="/staff">Today</Link><span aria-hidden="true">·</span><Link to="/staff/bookings">All bookings</Link></nav>
          <h1>Booking {b.reference}</h1>
        </div>
      </div>
      {actions.message && <p className="alert">{actions.message}</p>}
      {actions.notice && <p className="success" role="status">{actions.notice}</p>}
      <UnpaidWarning unpaid={actions.unpaid} onPaid={actions.paidThenCheckOut} onContinue={actions.checkOutAnyway} onDismiss={actions.dismissUnpaid} busy={busy} />

      <div className="detail-grid detail-flow">
        {/* Reading and tab order: summary, then what to do, then payments. On wide screens the actions move to
            the right column with grid areas, so the order stays the same for the keyboard. */}
        <section className="card detail-summary" aria-labelledby="booking-status">
          <div className="status-head">
            <h2 className="sr-only" id="booking-status">Booking status</h2>
            <span className="chip" data-status={b.status}>{STATUS_LABEL[b.status] || b.status}</span>
            {b.lateArrival && <span className="flag">Late arrival</span>}
            {b.overdueDeparture && <span className="flag">Overdue departure</span>}
          </div>
          {/* Google Calendar sync of this booking (FR-051): a failed update never blocks the booking itself. */}
          {b.calendarSync && (
            <p className="calendar-sync">
              <span className="chip" data-status={`SYNC_${b.calendarSync}`}>{CALENDAR_SYNC_LABEL[b.calendarSync] || b.calendarSync}</span>
            </p>
          )}
          <dl>
            <dt>Guest</dt><dd>{b.guestName}, {b.guestMobile}</dd>
            <dt>Booked by</dt><dd>{SOURCE_LABEL[b.source] || b.source}{b.onlineGuest ? ' (guest account)' : ''}</dd>
            <dt>Room</dt><dd>{b.roomNumber} ({b.roomTypeName})</dd>
            <dt>Dates</dt><dd>{formatDate(b.checkIn)} to {formatDate(b.checkOut)} ({b.nights} {b.nights === 1 ? 'night' : 'nights'})</dd>
            <dt>Rate</dt><dd>{peso(b.nightlyRate)} per night</dd>
            {b.status === 'PENDING' && <><dt>Answer by</dt><dd>{formatDateTime(b.expiresAt)} ({timeLeft(b.expiresAt)})</dd></>}
            {b.confirmedAt && <><dt>Confirmed</dt><dd>{formatDateTime(b.confirmedAt)}</dd></>}
            {b.checkedInAt && <><dt>Checked in</dt><dd>{formatDateTime(b.checkedInAt)}</dd></>}
            {b.checkedOutAt && <><dt>Checked out</dt><dd>{formatDateTime(b.checkedOutAt)}</dd></>}
            {b.statusReason && <><dt>Reason</dt><dd>{b.statusReason}</dd></>}
          </dl>
          <div className="money">
            <div><strong>{peso(b.totalAmount)}</strong><span>Total</span></div>
            <div><strong>{peso(b.amountPaid)}</strong><span>Paid</span></div>
            <div className={endedWithoutStay ? undefined : owes ? 'owed' : 'clear'}><strong>{balanceText(b)}</strong><span>Balance</span></div>
          </div>
        </section>

        <div className="stack detail-actions">
          <section className="card" aria-labelledby="todo-title">
            <h2 className="card-title" id="todo-title">What to do</h2>
            <div className="todo">
              {nothingToDo && <p className="note">Nothing to do for this booking.</p>}
              {a.confirm && <button type="button" disabled={busy} onClick={() => actions.confirm(b)}>Confirm request</button>}
              {b.status === 'PENDING' && !a.confirm && <p className="note">This request has expired and can no longer be confirmed.</p>}
              {a.decline && (
                <div className="field">
                  <label htmlFor="decline-reason">Decline reason (optional)</label>
                  <input id="decline-reason" maxLength={250} value={declineReason} onChange={(e) => setDeclineReason(e.target.value)} />
                  <button type="button" className="danger" disabled={busy} onClick={() => actions.decline(b, declineReason)}>Decline request</button>
                </div>
              )}
              {a.checkIn && <button type="button" disabled={busy} onClick={() => actions.checkIn(b)}>Check in</button>}
              {b.status === 'CONFIRMED' && !a.checkIn && <p className="note">Check-in is possible from {formatDate(b.checkIn)} until the day before check-out.</p>}
              {a.checkOut && <button type="button" disabled={busy} onClick={() => actions.checkOut(b)}>Check out</button>}
              {a.cancel && (
                <form onSubmit={onCancel} noValidate className="cancel-form">
                  <div className="field">
                    <label htmlFor="cancel-reason">Cancel reason (required)</label>
                    <input id="cancel-reason" maxLength={250} value={cancelReason} aria-invalid={!!cancelError}
                      onChange={(e) => setCancelReason(e.target.value)} placeholder="For example: guest did not arrive" />
                    {cancelError && <small className="error">{cancelError}</small>}
                  </div>
                  <button type="submit" className="danger" disabled={busy}>Cancel booking</button>
                </form>
              )}
            </div>
          </section>

          {a.change && (
            <section className="card" aria-labelledby="change-title">
              <h2 className="card-title" id="change-title">Change dates or room</h2>
              <ChangeStayForm key={`${b.id}-${b.roomId}-${b.checkIn}-${b.checkOut}`} booking={b} onSaved={onChanged} disabled={busy} savedMessage={changeNotice} />
            </section>
          )}
        </div>

        <section className="card detail-payments" aria-labelledby="payments-title">
          <h2 className="card-title" id="payments-title">Payments<span className="count">{payments.length}</span></h2>
          {voidNotice && <p className="success" role="status">{voidNotice}</p>}
          {payments.length === 0 ? <p className="empty">No payments yet.</p> : (
            <div className="table-wrap wide"><table>
              <thead><tr><th>Received</th><th className="num">Amount</th><th>Method</th><th>GCash reference</th><th>Received by</th>{isOwner && <th><span className="sr-only">Void</span></th>}</tr></thead>
              <tbody>
                {payments.map((p) => (
                  <tr key={p.id} data-voided={p.voided}>
                    <td><span className="main">{formatDateTime(p.receivedAt)}</span></td>
                    <td className="num" data-label="Amount">{p.voided ? <s>{peso(p.amount)}</s> : peso(p.amount)}
                      {p.voided && <small className="voided-note">Voided {formatDateTime(p.voidedAt)}: {p.voidReason}. Not counted in totals.</small>}</td>
                    <td data-label="Method">{p.method === 'GCASH' ? 'GCash' : 'Cash'}</td>
                    <td data-label="GCash reference">{p.gcashReference || '—'}</td>
                    <td data-label="Received by">{p.receivedByName}</td>
                    {isOwner && (
                      <td className="actions-cell">
                        {!p.voided && voiding !== p.id && (
                          <div className="actions">
                            <button type="button" className="link-danger" onClick={() => { setVoiding(p.id); setVoidReason(''); setVoidError(''); }}
                              aria-label={`Void the ${peso(p.amount)} payment of ${formatDateTime(p.receivedAt)}`}>Void</button>
                          </div>
                        )}
                        {voiding === p.id && (
                          <div className="field void-box">
                            <label htmlFor={`void-reason-${p.id}`}>Reason for voiding (required)</label>
                            <input id={`void-reason-${p.id}`} maxLength={250} value={voidReason} aria-invalid={!!voidError}
                              onChange={(e) => setVoidReason(e.target.value)} placeholder="For example: recorded twice" />
                            {voidError && <small className="error">{voidError}</small>}
                            <div className="actions">
                              <button type="button" className="danger solid" onClick={() => confirmVoid(p)}>Confirm void</button>
                              <button type="button" className="ghost" onClick={() => setVoiding(null)}>Keep payment</button>
                            </div>
                          </div>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table></div>
          )}
          {/* The server allows payments only for CONFIRMED, CHECKED_IN and CHECKED_OUT (FR-027), so a booking that
              ended without a stay never shows this form (ISS-10); its earlier payments stay listed above. */}
          {a.recordPayment && !endedWithoutStay && !actions.unpaid && (
            <>
              <h3 className="subhead">Record payment</h3>
              <PaymentForm key={`${b.id}-${b.balance}`} booking={b} onSaved={onPaymentSaved} disabled={busy} savedMessage={paidNotice}
                secondary={mainAction || !owes} />
            </>
          )}
        </section>

      </div>
    </>
  );
}
