import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { staffService } from '../services/bookingService';
import { formatDate } from '../services/format';
import { askConfirm } from '../components/ConfirmDialog';

const STATUSES = [
  { value: 'AVAILABLE', label: 'Available' },
  { value: 'OCCUPIED', label: 'Occupied' },
  { value: 'CLEANING', label: 'Cleaning' },
];
const label = (status) => STATUSES.find((s) => s.value === status)?.label || status;

/**
 * Room status board (FR-026) and room status changes (FR-025). Every active room with its status, the guest
 * staying now and the next arrival, and how many rooms are in each status. Each row and status cell carries
 * data-status for the colour coding added by the design. Changing a status: tap the new status (one action);
 * marking a room with a guest in it as available asks first (Q7).
 */
export default function RoomStatusPage() {
  const [board, setBoard] = useState(null);
  const [message, setMessage] = useState('');
  const [notice, setNotice] = useState('');
  const [busyId, setBusyId] = useState(null);

  const load = () => staffService.roomBoard().then(setBoard).catch((e) => setMessage(e.message));
  useEffect(() => { load(); }, []);

  const setStatus = async (room, status) => {
    setMessage(''); setNotice('');
    if (status === 'AVAILABLE' && room.currentGuest && !(await askConfirm({
      title: 'Mark room available?',
      message: `${room.currentGuest.guestName} is still checked in to room ${room.roomNumber}. Mark the room available anyway?`,
      confirmLabel: 'Mark available',
    }))) return;
    setBusyId(room.id);
    try {
      const updated = await staffService.setRoomStatus(room.id, status);
      setNotice(`Room ${updated.roomNumber} is now ${label(status).toLowerCase()}.`);
      await load();
    } catch (err) {
      setMessage(err.message);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Room Status</h1>
          <p className="meta">Check-in sets a room to occupied and check-out sets it to cleaning. Mark it available when it is ready.</p>
        </div>
      </div>
      {message && <p className="alert">{message}</p>}
      {notice && <p className="success" role="status">{notice}</p>}
      {board && (
        <section className="stats status-counts" aria-label="Rooms by status">
          {STATUSES.map((s) => (
            <div key={s.value} className="stat" data-status={s.value}><strong>{board.counts[s.value]}</strong><span>{s.label}</span></div>
          ))}
        </section>
      )}
      {!board ? <p className="loading">Loading...</p> : board.rooms.length === 0 ? <section className="card"><p className="empty">No rooms yet.</p></section> : (
        <ul className="room-board" aria-label="Rooms">
          {board.rooms.map((r) => (
            <li key={r.id} className="room-status" data-status={r.status}>
              <div className="room-status-head">
                <span className="room-tag" aria-hidden="true">{r.roomNumber}</span>
                <div>
                  <h2>Room {r.roomNumber}</h2>
                  <small>{r.roomTypeName}, up to {r.capacity} guests</small>
                </div>
                <span className="status-word" data-status={r.status}>{label(r.status)}</span>
              </div>
              <dl>
                <dt>Guest now</dt>
                <dd>{r.currentGuest
                  ? <><Link to={`/staff/bookings/${r.currentGuest.bookingId}`}>{r.currentGuest.guestName}</Link><br /><small>leaves {formatDate(r.currentGuest.checkOut)}</small></>
                  : '—'}</dd>
                <dt>Next arrival</dt>
                <dd>{r.nextArrival
                  ? <><Link to={`/staff/bookings/${r.nextArrival.bookingId}`}>{r.nextArrival.guestName}</Link><br />
                    <small>{r.nextArrival.late ? `Late: was due ${formatDate(r.nextArrival.checkIn)}` : formatDate(r.nextArrival.checkIn)}</small></>
                  : '—'}</dd>
              </dl>
              {/* One joined control with the same three choices; the current status is pressed (FR-025). */}
              <fieldset className="seg seg-joined">
                <legend>Change status</legend>
                {STATUSES.map((s) => (
                  <button key={s.value} type="button" data-status={s.value} className="seg-btn"
                    disabled={busyId === r.id || s.value === r.status} aria-pressed={s.value === r.status}
                    onClick={() => setStatus(r, s.value)}>{s.label}</button>
                ))}
              </fieldset>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
