import { Link } from 'react-router-dom';
import Welcome from '../components/Welcome';
import { dashboardService } from '../services/authService';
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
    </>
  );
}
