import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { staffService } from '../services/bookingService';
import { formatDate, formatDateTime, peso, timeLeft } from '../services/format';
import Icon from '../components/Icon';
import UnpaidWarning from './UnpaidWarning';
import useBookingActions from './useBookingActions';

/**
 * Staff Today screen, the guided daily checklist (FR-021): Pending requests (oldest first, with time left,
 * FR-014), Arrivals, In-house guests and Departures, each with a count. Confirm and decline are one tap
 * (FR-015, FR-016); check-in is tap + confirm (FR-022); check-out is one tap, or two with an unpaid balance (FR-024).
 */
export default function StaffDashboard() {
  const { refresh } = useAuth();
  const navigate = useNavigate();
  const [today, setToday] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [reasons, setReasons] = useState({});

  const load = useCallback(() => staffService.today().then(setToday).catch(async (err) => {
    if (err.status === 401) { await refresh(); navigate('/login', { replace: true }); }
    else setLoadError(err.message);
  }), [navigate, refresh]);
  useEffect(() => { load(); }, [load]);

  const actions = useBookingActions(load);

  if (loadError) return <p className="alert">{loadError}</p>;
  if (!today) return <p className="loading">Loading...</p>;
  const { pending, arrivals, inHouse, departures } = today;
  const busy = (b) => actions.busyId === b.id;

  const guestLink = (b) => <Link to={`/staff/bookings/${b.id}`}>{b.guestName}</Link>;
  const tag = (b) => <span className="room-tag sm"><span className="sr-only">Room </span>{b.roomNumber}</span>;

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Today</h1>
          <p className="meta">{formatDate(today.date)}. Work through the list from top to bottom.</p>
        </div>
        <Link className="button-link" to="/staff/walk-in"><Icon name="plus" />New walk-in</Link>
      </div>
      {actions.message && <p className="alert">{actions.message}</p>}
      {actions.notice && <p className="success" role="status">{actions.notice}</p>}
      <UnpaidWarning unpaid={actions.unpaid} onPaid={actions.paidThenCheckOut} onContinue={actions.checkOutAnyway} onDismiss={actions.dismissUnpaid}
        busy={actions.busyId !== null} />

      <section className="stats">
        <div className="stat"><strong>{pending.count}</strong><span>Pending requests</span></div>
        <div className="stat"><strong>{arrivals.count}</strong><span>Arrivals today</span></div>
        <div className="stat"><strong>{inHouse.count}</strong><span>In-house guests</span></div>
        <div className="stat"><strong>{departures.count}</strong><span>Departures today</span></div>
      </section>

      <div className="today-grid">
        <section className="card" data-section="pending" aria-labelledby="today-pending">
          <h2 className="card-title" id="today-pending">1. Pending requests<span className="count">{pending.count}</span></h2>
          {pending.count === 0 ? <p className="empty">No requests waiting.</p> : (
            <ul className="worklist">
              {pending.items.map((b) => (
                <li key={b.id} className="work-item">
                  {tag(b)}
                  <div>
                    <div className="who-line">{guestLink(b)}<small>{b.reference}</small></div>
                    <div className="detail">
                      <span>{formatDate(b.checkIn)} to {formatDate(b.checkOut)}</span>
                      <span><span className="time-left">{timeLeft(b.expiresAt)}</span> (by {formatDateTime(b.expiresAt)})</span>
                    </div>
                  </div>
                  <div className="item-actions">
                    <input aria-label={`Decline reason for ${b.guestName}`} placeholder="Decline reason (optional)" maxLength={250} value={reasons[b.id] || ''}
                      onChange={(e) => setReasons({ ...reasons, [b.id]: e.target.value })} />
                    <button type="button" disabled={busy(b)} onClick={() => actions.confirm(b)}>Confirm</button>
                    <button type="button" className="danger" disabled={busy(b)} onClick={() => actions.decline(b, reasons[b.id])}>Decline</button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card" data-section="arrivals" aria-labelledby="today-arrivals">
          <h2 className="card-title" id="today-arrivals">2. Arrivals today<span className="count">{arrivals.count}</span></h2>
          {arrivals.count === 0 ? <p className="empty">No arrivals.</p> : (
            <ul className="worklist">
              {arrivals.items.map((b) => (
                <li key={b.id} className="work-item">
                  {tag(b)}
                  <div>
                    <div className="who-line">{guestLink(b)}<small>{b.reference}, {b.guestMobile}</small></div>
                    <div className="detail">
                      <span>{formatDate(b.checkIn)} to {formatDate(b.checkOut)}</span>
                      <span>Balance <strong>{peso(b.balance)}</strong></span>
                    </div>
                    {b.lateArrival && <span className="flag">Late: was due {formatDate(b.checkIn)}</span>}
                  </div>
                  <div className="item-actions">
                    {b.actions.checkIn
                      ? <button type="button" disabled={busy(b)} onClick={() => actions.checkIn(b)}>Check in</button>
                      : <Link to={`/staff/bookings/${b.id}`}>Stay has ended. Open to cancel as a no-show</Link>}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card" data-section="in-house" aria-labelledby="today-inhouse">
          <h2 className="card-title" id="today-inhouse">3. In-house guests<span className="count">{inHouse.count}</span></h2>
          {inHouse.count === 0 ? <p className="empty">No guests staying.</p> : (
            <ul className="worklist">
              {inHouse.items.map((b) => (
                <li key={b.id} className="work-item">
                  {tag(b)}
                  <div>
                    <div className="who-line">{guestLink(b)}<small>{b.reference}</small></div>
                    <div className="detail">
                      <span>Leaves <strong>{formatDate(b.checkOut)}</strong></span>
                      <span>Balance <strong>{peso(b.balance)}</strong></span>
                    </div>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card" data-section="departures" aria-labelledby="today-departures">
          <h2 className="card-title" id="today-departures">4. Departures today<span className="count">{departures.count}</span></h2>
          {departures.count === 0 ? <p className="empty">No departures.</p> : (
            <ul className="worklist">
              {departures.items.map((b) => (
                <li key={b.id} className="work-item">
                  {tag(b)}
                  <div>
                    <div className="who-line">{guestLink(b)}<small>{b.reference}</small></div>
                    <div className="detail">
                      <span>Leaves <strong>{formatDate(b.checkOut)}</strong></span>
                      <span>Balance <strong>{peso(b.balance)}</strong></span>
                    </div>
                    {b.overdueDeparture && <span className="flag">Overdue</span>}
                  </div>
                  <div className="item-actions">
                    <button type="button" disabled={busy(b)} onClick={() => actions.checkOut(b)}>Check out</button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}
