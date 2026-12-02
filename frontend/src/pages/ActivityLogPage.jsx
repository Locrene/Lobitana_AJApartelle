import { useCallback, useEffect, useState } from 'react';
import FormField from '../components/FormField';
import { useAuth } from '../context/AuthContext';
import { staffAccountService } from '../services/authService';
import { auditService } from '../services/bookingService';
import { addDays, formatDate, formatDateTime, peso, STATUS_LABEL, todayInManila } from '../services/format';

const PAGE_SIZE = 50;
const ENTITY = { BOOKING: 'Booking', PAYMENT: 'Payment', EXPENSE: 'Expense' };
const ACTION = {
  CREATE: 'created', CONFIRM: 'confirmed', DECLINE: 'declined', CANCEL: 'cancelled', EXPIRE: 'expired',
  CHECK_IN: 'checked in', CHECK_OUT: 'checked out', CHANGE: 'changed', PAID: 'paid flag changed', VOID: 'voided',
};
const ROLE = { GUEST: 'Guest', STAFF: 'Front desk', OWNER: 'Owner' };

// Presentation of stored values for people: dates in Asia/Manila, money in pesos, plain labels.
const FIELD = {
  reference: 'Reference', status: 'Status', source: 'Booked by', roomNumber: 'Room', checkInDate: 'Check-in', checkOutDate: 'Check-out',
  guestName: 'Guest', guestMobile: 'Mobile number', nightlyRate: 'Rate per night', totalAmount: 'Total', paid: 'Fully paid',
  expiresAt: 'Answer due', statusReason: 'Reason', checkedOutWithUnpaidBalance: 'Checked out with unpaid balance',
  bookingId: 'Booking', amount: 'Amount', method: 'Paid by', gcashReference: 'GCash reference', receivedBy: 'Received by',
  receivedAt: 'Received', voidedAt: 'Voided', voidedBy: 'Voided by', voidReason: 'Void reason',
  category: 'Category', description: 'Description', expenseDate: 'Date', recordedBy: 'Recorded by',
};
// Internal ids shown through a readable twin (room number, category name) are left out.
const HIDDEN = ['roomId', 'categoryId'];
const SOURCE = { ONLINE: 'Online request', WALK_IN: 'Walk-in', PHONE: 'Phone' };
const METHOD = { CASH: 'Cash', GCASH: 'GCash' };
const DATE_FIELDS = ['checkInDate', 'checkOutDate', 'expenseDate'];
const TIME_FIELDS = ['expiresAt', 'receivedAt', 'voidedAt'];
const MONEY_FIELDS = ['nightlyRate', 'totalAmount', 'amount', 'checkedOutWithUnpaidBalance', 'balance', 'amountPaid'];
const PERSON_FIELDS = ['receivedBy', 'voidedBy', 'recordedBy'];

const fieldLabel = (k) => FIELD[k] || k.replace(/([A-Z])/g, ' $1').replace(/^./, (c) => c.toUpperCase());

function show(key, value, names) {
  if (value === null || value === undefined || value === '') return '—';
  if (DATE_FIELDS.includes(key)) return formatDate(value);
  if (TIME_FIELDS.includes(key)) return formatDateTime(value);
  if (MONEY_FIELDS.includes(key)) return peso(value);
  if (PERSON_FIELDS.includes(key)) return names[value] || `User #${value}`;
  if (key === 'status') return STATUS_LABEL[value] || value;
  if (key === 'source') return SOURCE[value] || value;
  if (key === 'method') return METHOD[value] || value;
  if (key === 'bookingId') return `#${value}`;
  if (typeof value === 'boolean') return value ? 'Yes' : 'No';
  return String(value);
}

/** What the row is about, from its stored values. */
function recordLabel(e) {
  const v = e.newValue || e.oldValue || {};
  if (e.entity === 'BOOKING') return `${v.reference || `#${e.entityId}`}${v.roomNumber ? `, room ${v.roomNumber}` : ''}`;
  if (e.entity === 'PAYMENT') return `#${e.entityId}: ${peso(v.amount)} ${v.method === 'GCASH' ? 'GCash' : 'cash'} for booking #${v.bookingId}`;
  if (e.entity === 'EXPENSE') return `#${e.entityId}: ${peso(v.amount)}${v.description ? `, ${v.description}` : ''}`;
  return `#${e.entityId}`;
}

/** The fields whose value changed, old → new (FR-038 shows old and new values). Null for a new record. */
function changes(e) {
  if (!e.oldValue) return null;
  const keys = Object.keys({ ...e.oldValue, ...(e.newValue || {}) }).filter((k) => !HIDDEN.includes(k));
  return keys.filter((k) => JSON.stringify(e.oldValue[k] ?? null) !== JSON.stringify(e.newValue?.[k] ?? null));
}

function Changes({ entry, names }) {
  const diff = changes(entry);
  if (diff === null) return <span className="new-record">New record</span>;
  if (diff.length === 0) return <span className="muted-text">No field changed</span>;
  return (
    <ul className="changes">
      {diff.map((k) => (
        <li key={k}>
          <span className="field-name">{fieldLabel(k)}:</span>
          <span className="old">{show(k, entry.oldValue[k], names)}</span>
          <span className="arrow" aria-label="changed to">→</span>
          <span className="new">{show(k, entry.newValue?.[k], names)}</span>
        </li>
      ))}
    </ul>
  );
}

/**
 * Owner activity log (FR-038): every create and update of bookings, payments and expenses, with the user, the date
 * and time, and the old and new values. Filter by date range and by staff member; newest first.
 */
export default function ActivityLogPage() {
  const { user } = useAuth();
  const today = todayInManila();
  const [filter, setFilter] = useState({ from: addDays(today, -6), to: today, userId: '' });
  const [applied, setApplied] = useState({ ...filter, page: 0 });
  const [people, setPeople] = useState([]);
  const [result, setResult] = useState(null);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');

  useEffect(() => {
    staffAccountService.list().then(setPeople).catch(() => setPeople([]));
  }, []);

  const load = useCallback(() => {
    setMessage(''); setErrors({});
    return auditService.search({ ...applied, size: PAGE_SIZE })
      .then(setResult)
      .catch((err) => { setErrors(err.fieldErrors || {}); setMessage(err.message); });
  }, [applied]);
  useEffect(() => { load(); }, [load]);

  const onChange = (e) => setFilter({ ...filter, [e.target.name]: e.target.value });
  const onSubmit = (e) => { e.preventDefault(); setApplied({ ...filter, page: 0 }); };

  // Names for the user ids stored in payments and expenses, from the people already listed in the filter.
  const names = Object.fromEntries([...people, ...(user ? [user] : [])].map((p) => [p.id, p.fullName]));

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Activity Log</h1>
          <p className="meta">Who created or changed bookings, payments and expenses, and when. Newest first.</p>
        </div>
      </div>
      {message && <p className="alert">{message}</p>}
      <form className="card" onSubmit={onSubmit} noValidate aria-label="Filter activity">
        <div className="filter-bar">
          <FormField label="From" name="from" type="date" value={filter.from} onChange={onChange} error={errors.from} />
          <FormField label="To" name="to" type="date" value={filter.to} onChange={onChange} error={errors.to} />
          <div className="field">
            <label htmlFor="activity-user">Done by</label>
            <select id="activity-user" name="userId" value={filter.userId} onChange={onChange}>
              <option value="">Everyone</option>
              {user && <option value={user.id}>{user.fullName} (owner)</option>}
              {people.map((p) => <option key={p.id} value={p.id}>{p.fullName}{p.active ? '' : ' (deactivated)'}</option>)}
            </select>
          </div>
          <button type="submit">Show activity</button>
        </div>
      </form>
      <section className="card" aria-labelledby="changes-title">
        <h2 className="card-title" id="changes-title">Changes{result && <span className="count">{result.totalItems}</span>}</h2>
        {!result ? <p className="loading">Loading...</p> : result.items.length === 0 ? <p className="empty">No activity for these filters.</p> : (
          <div className="table-wrap wide"><table className="log">
            <thead><tr><th>When</th><th>Who</th><th>What</th><th>Record</th><th>Old → new</th></tr></thead>
            <tbody>
              {result.items.map((e) => (
                <tr key={e.id} data-entity={e.entity} data-action={e.action}>
                  <td className="when"><span className="main">{formatDateTime(e.changedAt)}</span></td>
                  <td data-label="Who">{e.changedByName ? <>{e.changedByName}<br /><small>{ROLE[e.changedByRole] || e.changedByRole}</small></> : 'System (automatic)'}</td>
                  <td data-label="What"><span className="what">{ENTITY[e.entity] || e.entity} {ACTION[e.action] || e.action}</span></td>
                  <td data-label="Record">{recordLabel(e)}</td>
                  <td className="wide" data-label="Old → new"><Changes entry={e} names={names} /></td>
                </tr>
              ))}
            </tbody>
          </table></div>
        )}
        {result && result.totalPages > 1 && (
          <div className="pager">
            <button type="button" className="outline" disabled={applied.page === 0}
              onClick={() => setApplied({ ...applied, page: applied.page - 1 })}>Previous</button>
            <span>Page {applied.page + 1} of {result.totalPages}</span>
            <button type="button" className="outline" disabled={applied.page + 1 >= result.totalPages}
              onClick={() => setApplied({ ...applied, page: applied.page + 1 })}>Next</button>
          </div>
        )}
      </section>
    </>
  );
}
