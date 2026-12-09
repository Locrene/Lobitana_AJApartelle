import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import FormField from '../components/FormField';
import { ownerRoomService } from '../services/bookingService';
import { peso } from '../services/format';
import { validateRoom } from '../services/validation';
import RoomsRatesTabs from './RoomsRatesTabs';
import InlineStatus from '../components/InlineStatus';
import { askConfirm } from '../components/ConfirmDialog';

const EMPTY = { roomNumber: '', roomTypeId: '' };
const STATUS = { AVAILABLE: 'Available', OCCUPIED: 'Occupied', CLEANING: 'Cleaning' };

/**
 * Owner-only: add, edit, deactivate and reactivate rooms (FR-059). Deactivated rooms are hidden from guests
 * and availability; their bookings are kept. A room with a guest staying or upcoming bookings can't be deactivated.
 */
export default function OwnerRoomsPage() {
  const [rooms, setRooms] = useState(null);
  const [types, setTypes] = useState([]);
  const [form, setForm] = useState(EMPTY);
  const [editing, setEditing] = useState(null);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [notice, setNotice] = useState(''); // table actions (deactivate, reactivate)
  const [saved, setSaved] = useState(''); // the form's success, shown beside its button
  const [busy, setBusy] = useState(false);

  const load = () => Promise.all([ownerRoomService.listRooms(), ownerRoomService.listTypes()])
    .then(([r, t]) => { setRooms(r); setTypes(t); })
    .catch((e) => setMessage(e.message));
  useEffect(() => { load(); }, []);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const edit = (r) => {
    setEditing(r);
    setForm({ roomNumber: r.roomNumber, roomTypeId: String(r.roomType.id) });
    setErrors({}); setMessage(''); setNotice(''); setSaved('');
  };

  const reset = () => { setEditing(null); setForm(EMPTY); setErrors({}); };

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage(''); setNotice(''); setSaved('');
    const errs = validateRoom(form);
    setErrors(errs);
    if (Object.keys(errs).length) return;
    const data = { roomNumber: form.roomNumber.trim().toUpperCase(), roomTypeId: Number(form.roomTypeId) };
    setBusy(true);
    try {
      if (editing) {
        await ownerRoomService.updateRoom(editing.id, { ...data, active: editing.active });
        setSaved(`Room ${data.roomNumber} saved`);
      } else {
        await ownerRoomService.createRoom(data);
        setSaved(`Room ${data.roomNumber} added`);
      }
      reset();
      load();
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  };

  const toggleActive = async (r) => {
    setMessage(''); setNotice(''); setSaved('');
    if (r.active && !(await askConfirm({
      title: 'Deactivate room?',
      message: `Deactivate room ${r.roomNumber}? Guests will no longer see or book it.`,
      confirmLabel: 'Deactivate',
      destructive: true,
    }))) return;
    try {
      await ownerRoomService.updateRoom(r.id, { roomNumber: r.roomNumber, roomTypeId: r.roomType.id, active: !r.active });
      setNotice(`Room ${r.roomNumber} ${r.active ? 'deactivated' : 'reactivated'}.`);
      load();
    } catch (err) { setMessage(err.message); }
  };

  return (
    <>
      <RoomsRatesTabs current="/owner/rooms" />
      {message && <p className="alert">{message}</p>}
      {notice && <p className="success" role="status">{notice}</p>}
      {types.length === 0 && rooms && (
        <p className="hint lead-note">Add a room type first: <Link className="text-link" to="/owner/room-types">Types &amp; rates tab</Link></p>
      )}
      <div className="split">
        <form className="card form-stack" onSubmit={onSubmit} noValidate>
          <h2 className="card-title">{editing ? `Edit room ${editing.roomNumber}` : 'Add room'}</h2>
          <FormField label="Room number" name="roomNumber" value={form.roomNumber} onChange={onChange} error={errors.roomNumber}
            hint="Up to 10 letters, digits or dashes, for example 203 or 2A." maxLength={10} />
          <div className="field">
            <label htmlFor="room-type">Room type</label>
            <select id="room-type" name="roomTypeId" value={form.roomTypeId} onChange={onChange} aria-invalid={!!errors.roomTypeId}>
              <option value="">Choose a room type</option>
              {types.map((t) => <option key={t.id} value={t.id}>{t.name} ({t.capacity} guests, {peso(t.nightlyRate)} per night)</option>)}
            </select>
            {errors.roomTypeId && <small className="error">{errors.roomTypeId}</small>}
          </div>
          <div className="submit-row">
            <button type="submit" disabled={busy || types.length === 0}>{busy ? 'Saving...' : editing ? 'Save changes' : 'Add room'}</button>
            {editing && <button type="button" className="ghost" onClick={reset}>Cancel editing</button>}
            <InlineStatus>{saved}</InlineStatus>
          </div>
        </form>
        <section className="card">
          <h2 className="card-title">All rooms{rooms && <span className="count">{rooms.length}</span>}</h2>
          {!rooms ? <p className="loading">Loading...</p> : rooms.length === 0 ? <p className="empty">No rooms yet.</p> : (
            <div className="table-wrap wide rates-list"><table>
              <thead><tr><th>Room</th><th>Type</th><th className="num">Per night</th><th>Housekeeping</th><th>Open for booking</th><th><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>
                {rooms.map((r) => (
                  <tr key={r.id}>
                    <td><span className="main">Room {r.roomNumber}</span></td>
                    <td data-label="Type">{r.roomType.name}</td>
                    <td className="num" data-label="Per night">{peso(r.roomType.nightlyRate)}</td>
                    <td data-label="Housekeeping"><span className="chip" data-status={r.status}>{STATUS[r.status] || r.status}</span></td>
                    <td data-label="Open for booking"><span className={r.active ? 'chip chip-green' : 'chip chip-gray'}>{r.active ? 'Yes' : 'Deactivated'}</span></td>
                    <td className="actions-cell">
                      <div className="actions">
                        <button type="button" className="outline" onClick={() => edit(r)}>Edit</button>
                        <button type="button" className={r.active ? 'danger' : 'outline'} onClick={() => toggleActive(r)}>
                          {r.active ? 'Deactivate' : 'Reactivate'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table></div>
          )}
        </section>
      </div>
    </>
  );
}
