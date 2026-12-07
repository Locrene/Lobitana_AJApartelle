import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Welcome from '../components/Welcome';
import { dashboardService } from '../services/authService';
import { calendarSyncService } from '../services/bookingService';
import { formatDateTime, peso } from '../services/format';
import useDashboard from './useDashboard';

/**
 * Owner dashboard (FR-035): rooms occupied versus total rooms, today's income, today's expenses and pending
 * requests, read when the page loads, so every transaction saved until then is included. Reload to refresh.
 */
export default function OwnerDashboard() {
  const { data, error } = useDashboard(dashboardService.owner);
  if (error) return <p className="alert">{error}</p>;
  if (!data) return <p className="loading">Loading...</p>;
  const t = data.today;
  const a = data.accounts;
  const r = data.rooms;
  // First set up room types and rooms (FR-059, FR-060); guests can book only once rooms exist.
  const next = r.roomTypes === 0
    ? { text: 'Add your room types and nightly rates first.', to: '/owner/room-types', label: 'Set up room types' }
    : r.active === 0
      ? { text: 'Add your rooms so guests can book them.', to: '/owner/rooms', label: 'Add rooms' }
      : t.pendingRequests > 0
        ? { text: `${t.pendingRequests} booking ${t.pendingRequests === 1 ? 'request is' : 'requests are'} waiting for an answer.`, to: '/staff', label: 'Open Today' }
        : { text: 'See today\'s arrivals, guests and departures.', to: '/staff', label: 'Open Today' };
  return (
    <>
      <Welcome display fullName={data.fullName} intro="Here is how AJ Apartelle is doing today." next={next} />
      <h2 className="section-label">Today</h2>
      <section className="stats lead" aria-label="Today">
        <div className="stat"><strong>{t.occupiedRooms} / {t.totalRooms}</strong><span>Rooms occupied</span></div>
        <div className="stat"><strong>{peso(t.todayIncome)}</strong><span>Income today</span></div>
        <div className="stat"><strong>{peso(t.todayExpenses)}</strong><span>Expenses today</span></div>
        <div className="stat"><strong>{t.pendingRequests}</strong><span>Pending requests</span></div>
      </section>
      <p className="meta stat-note">Figures as of {formatDateTime(t.asOf)}. <Link className="text-link" to="/staff/expenses">See today&apos;s expenses</Link></p>
      <h2 className="section-label">Rooms and accounts</h2>
      <section className="stats" aria-label="Set-up">
        <div className="stat"><strong>{r.inactive}</strong><span>Deactivated rooms</span></div>
        <div className="stat"><strong>{r.roomTypes}</strong><span>Room types</span></div>
        <div className="stat"><strong>{a.guests}</strong><span>Guest accounts</span></div>
        <div className="stat"><strong>{a.activeStaff} / {a.staff}</strong><span>Active staff</span></div>
      </section>
      {data.calendar && <CalendarSync calendar={data.calendar} />}
    </>
  );
}

const SYNC_ACTION = { CALENDAR_CREATE: 'add to calendar', CALENDAR_UPDATE: 'update on calendar', CALENDAR_DELETE: 'remove from calendar' };

/**
 * Google Calendar sync at a glance (FR-051): whether sync is on, how many updates wait, and the ones that failed
 * after 24 hours of retries, each linked to its booking. A failed update never blocked the booking itself.
 */
function CalendarSync({ calendar }) {
  const [failed, setFailed] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    if (calendar.failed === 0) return;
    calendarSyncService.list({ status: 'FAILED' }).then(setFailed)
      .catch((e) => { if (!e.sessionEnded) setError(e.message); });
  }, [calendar.failed]);

  return (
    <>
      <h2 className="section-label">Google Calendar</h2>
      <section className="card" aria-label="Google Calendar sync">
        <p className="calendar-sync">
          {calendar.enabled
            ? <span className="chip" data-status="SYNC_SYNCED">Sync is on</span>
            : <span className="chip" data-status="SYNC_OFF">Sync is off on this server</span>}
        </p>
        <p className="meta">
          {calendar.enabled
            ? 'Confirmed bookings are added to the shared calendar within a few minutes. A failed update is tried again every 5 minutes for 24 hours.'
            : 'Bookings are saved as usual. Calendar updates wait and are sent once sync is turned on.'}
        </p>
        <section className="stats" aria-label="Calendar updates">
          <div className="stat"><strong>{calendar.waiting}</strong><span>Waiting to sync</span></div>
          <div className="stat"><strong>{calendar.failed}</strong><span>Failed</span></div>
        </section>
        {error && <p className="alert">{error}</p>}
        {calendar.failed > 0 && !failed && !error && <p className="loading">Loading...</p>}
        {failed && failed.items.length > 0 && (
          <ul className="sync-list" aria-label="Failed calendar updates">
            {failed.items.map((m) => (
              <li key={m.id}>
                <Link to={`/staff/bookings/${m.bookingId}`}>{m.reference || `Booking ${m.bookingId}`}</Link>
                <span>Could not {SYNC_ACTION[m.type] || m.type}</span>
                <small>Reason: {m.lastError} · {m.attempts} {m.attempts === 1 ? 'try' : 'tries'} since {formatDateTime(m.firstAttemptedAt)}</small>
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  );
}
