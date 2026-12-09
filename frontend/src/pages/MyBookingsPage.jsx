import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Icon from '../components/Icon';
import Pager from '../components/Pager';
import { dashboardService } from '../services/authService';
import { bookingService } from '../services/bookingService';
import { balanceText, formatDate, formatDateTime, peso, STATUS_LABEL } from '../services/format';
import useDashboard from './useDashboard';
import { askConfirm } from '../components/ConfirmDialog';

// Tabs: upcoming (still to stay or staying now), past (checked out, or a stay whose check-out date has passed),
// cancelled (cancelled, declined or expired). The server filters and orders each tab and pages it (audit 2.3);
// the counts come from GET /guest/dashboard (bookings.tabs), so they cover every page.
const TABS = [{ key: 'upcoming', label: 'Upcoming' }, { key: 'past', label: 'Past' }, { key: 'cancelled', label: 'Cancelled' }];

/**
 * The guest's page, opened after sign-in (Increment 1 role-based dashboard): a summary of the next booking and the
 * counts (GET /guest/dashboard), then the guest's own bookings (FR-011), one tab and one page at a time, with
 * cancellation before the check-in date (FR-012). Account details live on My Profile (the name in the header).
 * Cancelling takes two actions: Cancel, then confirm; the summary and the page reload afterwards.
 */
export default function MyBookingsPage() {
  const [list, setList] = useState(null); // one page: { items, page, size, totalItems, totalPages }
  const [view, setView] = useState({ tab: 'upcoming', page: 0 });
  const [reloads, setReloads] = useState(0);
  const [loading, setLoading] = useState(true);
  const [message, setMessage] = useState('');
  const [notice, setNotice] = useState('');
  const [busyId, setBusyId] = useState(null);
  const { tab } = view;

  const summary = useDashboard(dashboardService.guest);

  useEffect(() => {
    let stale = false;
    setLoading(true);
    bookingService.mine({ tab: view.tab, page: view.page })
      .then((res) => {
        if (stale) return;
        // A page past the end (e.g. after cancelling the last booking on it): show the last page instead.
        if (res.items.length === 0 && res.page > 0 && res.totalPages > 0) setView((v) => ({ ...v, page: res.totalPages - 1 }));
        else setList(res);
      })
      .catch((e) => { if (!stale && !e.sessionEnded) setMessage(e.message); })
      .finally(() => { if (!stale) setLoading(false); });
    return () => { stale = true; };
  }, [view, reloads]);

  const load = () => { setReloads((n) => n + 1); return summary.reload(); };
  const openTab = (key) => { if (key !== tab) { setList(null); setView({ tab: key, page: 0 }); } };

  const cancel = async (b) => {
    setMessage(''); setNotice('');
    const ok = await askConfirm({
      title: 'Cancel booking?',
      message: `Cancel booking ${b.reference} for room ${b.roomNumber}, ${formatDate(b.checkIn)} to ${formatDate(b.checkOut)}?`,
      confirmLabel: 'Yes, cancel booking',
      destructive: true,
    });
    if (!ok) return;
    setBusyId(b.id);
    try {
      await bookingService.cancel(b.id);
      setNotice(`Booking ${b.reference} is cancelled.`);
      await load();
    } catch (err) {
      setMessage(err.message);
      await load();
    } finally {
      setBusyId(null);
    }
  };

  const counts = summary.data?.bookings.tabs;
  const hasBookings = counts && counts.upcoming + counts.past + counts.cancelled > 0;
  const shown = list?.items;

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>My Bookings</h1>
          <p className="meta">Your booking requests and stays. You can cancel before the check-in date.</p>
        </div>
        {/* One "Book a room" button: here when there is an upcoming stay (or the summary failed), else in the empty-state card. */}
        {(summary.data ? !!summary.data.bookings.next : !!summary.error) && (
          <Link className="button-link" to="/book"><Icon name="plus" />Book a room</Link>
        )}
      </div>
      {summary.error && <p className="alert">{summary.error}</p>}
      {message && <p className="alert">{message}</p>}
      {notice && <p className="success" role="status">{notice}</p>}

      {/* Dashboard summary (Increment 1 guest dashboard): the next booking and the counts, from /guest/dashboard */}
      {summary.data && (summary.data.bookings.next ? (
        <section className="stay-card" aria-labelledby="next-stay">
          <div className="stay-main">
            <span className="room-tag" aria-hidden="true">{summary.data.bookings.next.roomNumber}</span>
            <div className="stay-text">
              <p className="stay-kicker" id="next-stay">Next booking · {summary.data.bookings.next.reference}</p>
              <h2 className="type-name">Room {summary.data.bookings.next.roomNumber} · {summary.data.bookings.next.roomTypeName}</h2>
              <p className="stay-dates">{formatDate(summary.data.bookings.next.checkIn)} to {formatDate(summary.data.bookings.next.checkOut)}</p>
              <div className="stay-meta">
                <span className="chip" data-status={summary.data.bookings.next.status}>{STATUS_LABEL[summary.data.bookings.next.status] || summary.data.bookings.next.status}</span>
                <span>Balance <strong>{peso(summary.data.bookings.next.balance)}</strong></span>
              </div>
            </div>
          </div>
          <dl className="stay-counts">
            <div><dt>Current and upcoming</dt><dd>{summary.data.bookings.upcoming}</dd></div>
            <div><dt>Waiting for confirmation</dt><dd>{summary.data.bookings.pending}</dd></div>
          </dl>
        </section>
      ) : (
        <section className="stay-card empty-stay" aria-labelledby="no-stay">
          <div className="stay-text">
            <h2 className="type-name" id="no-stay">No upcoming stay</h2>
            <p className="stay-dates">Choose your dates and request a room.</p>
          </div>
          <div className="stay-actions">
            <Link className="button-link" to="/book"><Icon name="plus" />Book a room</Link>
          </div>
        </section>
      ))}

      {!counts ? (summary.error ? null : <p className="loading">Loading...</p>) : !hasBookings ? null : (
        <>
          <div className="tabs booking-tabs" role="tablist" aria-label="My bookings">
            {TABS.map((t) => (
              <button key={t.key} type="button" role="tab" id={`tab-${t.key}`} aria-controls="bookings-panel"
                aria-selected={tab === t.key} className={tab === t.key ? 'tab active' : 'tab'} onClick={() => openTab(t.key)}>
                {t.label}<span className="tab-count">{counts[t.key]}</span>
              </button>
            ))}
          </div>
          <div id="bookings-panel" role="tabpanel" aria-labelledby={`tab-${tab}`} aria-busy={loading}>
            {!shown ? <p className="loading">Loading...</p> : shown.length === 0 ? <p className="empty">No bookings here.</p> : (
              <ul className="booking-cards">
                {shown.map((b) => (
                  <li key={b.id} className="booking-card">
                    <div className="booking-card-head">
                      <span className="room-tag sm" aria-hidden="true">{b.roomNumber}</span>
                      <div className="booking-card-title">
                        <p className="room-no">{b.reference}</p>
                        <h2 className="type-name">Room {b.roomNumber} · {b.roomTypeName}</h2>
                      </div>
                      <span className="chip" data-status={b.status}>{STATUS_LABEL[b.status] || b.status}</span>
                    </div>
                    <p className="booking-dates">{formatDate(b.checkIn)} to {formatDate(b.checkOut)} · {b.nights} {b.nights === 1 ? 'night' : 'nights'}</p>
                    {b.status === 'PENDING' && b.expiresAt && <p className="hint">Answer due by {formatDateTime(b.expiresAt)}</p>}
                    {b.statusReason && <p className="hint">Reason: {b.statusReason}</p>}
                    <dl className="booking-money">
                      <div><dt>Total</dt><dd>{peso(b.totalAmount)}</dd></div>
                      <div><dt>Paid</dt><dd>{peso(b.amountPaid)}</dd></div>
                      {/* ISS-10: a booking that ended without a stay shows "Nothing owed", not its balance. */}
                      <div><dt>Balance</dt><dd>{balanceText(b)}</dd></div>
                    </dl>
                    {b.canCancel && (
                      <div className="actions">
                        <button type="button" className="danger" disabled={busyId === b.id} onClick={() => cancel(b)}>
                          {busyId === b.id ? 'Cancelling...' : 'Cancel'}
                        </button>
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
            {list && <Pager page={list.page} totalPages={list.totalPages} busy={loading} label="Booking pages"
              onPage={(page) => setView({ ...view, page })} />}
          </div>
        </>
      )}

    </>
  );
}
