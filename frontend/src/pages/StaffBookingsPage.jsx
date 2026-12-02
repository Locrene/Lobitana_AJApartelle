import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import FormField from '../components/FormField';
import Icon from '../components/Icon';
import { staffService } from '../services/bookingService';
import { formatDate, peso, STATUS_LABEL } from '../services/format';

// Status choices; the default shows the bookings staff still act on.
const FILTERS = [
  { value: 'OPEN', label: 'Pending and confirmed', statuses: ['PENDING', 'CONFIRMED'] },
  { value: 'PENDING', label: 'Waiting for confirmation', statuses: ['PENDING'] },
  { value: 'CONFIRMED', label: 'Confirmed', statuses: ['CONFIRMED'] },
  { value: 'CHECKED_IN', label: 'Checked in', statuses: ['CHECKED_IN'] },
  { value: 'CHECKED_OUT', label: 'Checked out', statuses: ['CHECKED_OUT'] },
  { value: 'CANCELLED', label: 'Cancelled', statuses: ['CANCELLED'] },
  { value: 'DECLINED', label: 'Declined', statuses: ['DECLINED'] },
  { value: 'EXPIRED', label: 'Expired', statuses: ['EXPIRED'] },
];

/**
 * All bookings for staff and the owner, upcoming first, so any future booking can be opened to take a payment
 * or cancel it (FR-019). Filter by status and check-in date range.
 */
export default function StaffBookingsPage() {
  const [filter, setFilter] = useState({ status: 'OPEN', from: '', to: '' });
  const [bookings, setBookings] = useState(null);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');

  const load = useCallback((f) => {
    setMessage(''); setErrors({});
    const statuses = FILTERS.find((x) => x.value === f.status).statuses;
    return staffService.bookings({ status: statuses, from: f.from, to: f.to })
      .then(setBookings)
      .catch((err) => { setErrors(err.fieldErrors || {}); setMessage(err.message); });
  }, []);
  useEffect(() => { load({ status: 'OPEN', from: '', to: '' }); }, [load]);

  const onChange = (e) => setFilter({ ...filter, [e.target.name]: e.target.value });
  const onSubmit = (e) => { e.preventDefault(); load(filter); };

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Bookings</h1>
          <p className="meta">Upcoming first. Open a booking to confirm, check in, check out or cancel it.</p>
        </div>
        <Link className="button-link" to="/staff/walk-in"><Icon name="plus" />New walk-in</Link>
      </div>
      {message && <p className="alert">{message}</p>}
      <form className="card" onSubmit={onSubmit} noValidate aria-label="Filter bookings">
        <div className="filter-bar">
          <div className="field">
            <label htmlFor="status-filter">Show</label>
            <select id="status-filter" name="status" value={filter.status} onChange={onChange}>
              {FILTERS.map((f) => <option key={f.value} value={f.value}>{f.label}</option>)}
            </select>
          </div>
          <FormField label="Check-in from" name="from" type="date" value={filter.from} onChange={onChange} error={errors.from} />
          <FormField label="Check-in to" name="to" type="date" value={filter.to} onChange={onChange} error={errors.to} />
          <button type="submit">Show bookings</button>
        </div>
      </form>
      <section className="card" aria-labelledby="results-title">
        <h2 className="card-title" id="results-title">Results{bookings && <span className="count">{bookings.length}</span>}</h2>
        {!bookings ? <p className="loading">Loading...</p> : bookings.length === 0 ? <p className="empty">No bookings match.</p> : (
          <div className="table-wrap wide"><table>
            <thead><tr><th>Reference</th><th>Guest</th><th>Room</th><th>Dates</th><th>Status</th><th className="num">Balance</th><th><span className="sr-only">Open</span></th></tr></thead>
            <tbody>
              {bookings.map((b) => (
                <tr key={b.id}>
                  <td><span className="main">{b.reference}</span></td>
                  <td data-label="Guest">{b.guestName}<br /><small>{b.guestMobile}</small></td>
                  <td data-label="Room">{b.roomNumber}</td>
                  <td data-label="Dates">{formatDate(b.checkIn)} to {formatDate(b.checkOut)}</td>
                  <td data-label="Status"><span className="chip" data-status={b.status}>{STATUS_LABEL[b.status] || b.status}</span></td>
                  <td className="num" data-label="Balance">{peso(b.balance)}</td>
                  <td className="actions-cell"><div className="actions"><Link className="button-link outline" to={`/staff/bookings/${b.id}`}>Open</Link></div></td>
                </tr>
              ))}
            </tbody>
          </table></div>
        )}
      </section>
    </>
  );
}
