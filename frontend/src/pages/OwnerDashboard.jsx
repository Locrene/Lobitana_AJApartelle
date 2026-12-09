import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Icon from '../components/Icon';
import Welcome from '../components/Welcome';
import { dashboardService } from '../services/authService';
import { calendarSyncService, staffService } from '../services/bookingService';
import { formatDateTime, peso } from '../services/format';
import useDashboard from './useDashboard';

const plural = (n, one, many) => `${n} ${n === 1 ? one : many}`;

/**
 * Owner dashboard (FR-035): rooms occupied versus total rooms, today's income, today's expenses and pending
 * requests, read when the page loads, so every transaction saved until then is included. Reload to refresh.
 * Order: what needs the owner's attention first (each item links to where to act), then today's figures,
 * then set-up counts and Google Calendar sync (FR-051).
 */
export default function OwnerDashboard() {
  const { data, error } = useDashboard(dashboardService.owner);
  // Today's arrivals and departures come from the front-desk Today list (FR-021); the dashboard still works without it.
  const [desk, setDesk] = useState(null);
  useEffect(() => { staffService.today().then(setDesk).catch(() => {}); }, []);

  if (error) return <p className="alert">{error}</p>;
  if (!data) return <p className="loading">Loading...</p>;
  const t = data.today;
  const a = data.accounts;
  const r = data.rooms;
  const cal = data.calendar;

  const attention = [];
  // First set up room types and rooms (FR-059, FR-060); guests can book only once rooms exist.
  if (r.roomTypes === 0) attention.push({ key: 'types', count: 0, title: 'No room types yet', text: 'Add your room types and nightly rates first.', to: '/owner/room-types', action: 'Set up room types' });
  else if (r.active === 0) attention.push({ key: 'rooms', count: 0, title: 'No rooms yet', text: 'Add your rooms so guests can book them.', to: '/owner/rooms', action: 'Add rooms' });
  if (t.pendingRequests > 0) attention.push({ key: 'pending', count: t.pendingRequests, title: plural(t.pendingRequests, 'booking request', 'booking requests'), text: 'Waiting for the front desk to confirm or decline.', to: '/staff', action: 'Open Today', tone: 'wait' });
  if (desk && desk.arrivals.count > 0) {
    const late = desk.arrivals.items.filter((b) => b.lateArrival).length;
    attention.push({ key: 'arrivals', count: desk.arrivals.count, title: plural(desk.arrivals.count, 'arrival', 'arrivals'), text: late ? `${late} late, not checked in yet.` : 'Expected to check in today.', to: '/staff', action: 'Open Today', tone: late ? 'end' : undefined });
  }
  if (desk && desk.departures.count > 0) {
    const overdue = desk.departures.items.filter((b) => b.overdueDeparture).length;
    attention.push({ key: 'departures', count: desk.departures.count, title: plural(desk.departures.count, 'departure', 'departures'), text: overdue ? `${overdue} overdue, not checked out yet.` : 'Due to check out today.', to: '/staff', action: 'Open Today', tone: overdue ? 'end' : undefined });
  }
  if (cal && cal.failed > 0) attention.push({ key: 'sync', count: cal.failed, title: plural(cal.failed, 'calendar update failed', 'calendar updates failed'), text: 'The bookings are saved; only the shared calendar is out of date.', href: '#calendar-sync', action: 'See which', tone: 'end' });

  return (
    <>
      <Welcome fullName={data.fullName} />

      <section className="card attention" aria-labelledby="attention-title">
        <h2 className="card-title" id="attention-title">Needs attention{attention.length > 0 && <span className="count">{attention.length}</span>}</h2>
        {attention.length === 0 ? (
          <p className="all-clear"><Icon name="checkCircle" />Nothing needs you right now. New requests, arrivals and departures show up here.</p>
        ) : (
          <ul className="attention-list">
            {attention.map((item) => {
              const body = (
                <>
                  <span className="att-count" data-tone={item.tone}>{item.count}</span>
                  <span className="att-text"><strong>{item.title}</strong><small>{item.text}</small></span>
                  <span className="att-go">{item.action}<Icon name="chevron" /></span>
                </>
              );
              return (
                <li key={item.key}>
                  {item.href ? <a href={item.href}>{body}</a> : <Link to={item.to}>{body}</Link>}
                </li>
              );
            })}
          </ul>
        )}
      </section>

      <h2 className="section-label">Today</h2>
      <section className="stats today-figures" aria-label="Today">
        <div className="stat"><strong>{t.occupiedRooms} / {t.totalRooms}</strong><span>Rooms occupied</span></div>
        <div className="stat"><strong>{peso(t.todayIncome)}</strong><span>Income today</span></div>
        <div className="stat"><strong>{peso(t.todayExpenses)}</strong><span>Expenses today</span></div>
        <div className="stat"><strong>{t.pendingRequests}</strong><span>Pending requests</span></div>
      </section>
      <p className="meta stat-note">Figures as of {formatDateTime(t.asOf)}. <Link className="text-link" to="/staff/expenses">See today&apos;s expenses</Link></p>

      <div className="dash-secondary">
        <section className="card" aria-labelledby="setup-title">
          <h2 className="card-title" id="setup-title">Rooms and accounts</h2>
          <dl className="facts">
            <div><dt>Room types</dt><dd>{r.roomTypes}</dd></div>
            <div><dt>Deactivated rooms</dt><dd>{r.inactive}</dd></div>
            <div><dt>Active staff</dt><dd>{a.activeStaff} / {a.staff}</dd></div>
            <div><dt>Guest accounts</dt><dd>{a.guests}</dd></div>
          </dl>
        </section>
        {cal && <CalendarSync calendar={cal} />}
      </div>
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
    <section className="card" id="calendar-sync" aria-labelledby="calendar-title">
      <h2 className="card-title" id="calendar-title">Google Calendar
        {calendar.enabled
          ? <span className="chip" data-status="SYNC_SYNCED">Sync is on</span>
          : <span className="chip" data-status="SYNC_OFF">Sync is off on this server</span>}
      </h2>
      <dl className="facts">
        <div><dt>Waiting to sync</dt><dd>{calendar.waiting}</dd></div>
        <div><dt>Failed</dt><dd data-tone={calendar.failed > 0 ? 'end' : undefined}>{calendar.failed}</dd></div>
      </dl>
      <p className="meta">
        {calendar.enabled
          ? 'Confirmed bookings are added to the shared calendar within a few minutes. A failed update is tried again every 5 minutes for 24 hours.'
          : 'Bookings are saved as usual. Calendar updates wait and are sent once sync is turned on.'}
      </p>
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
  );
}
