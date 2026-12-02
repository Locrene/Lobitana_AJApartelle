import { useEffect, useState } from 'react';
import FormField from '../components/FormField';
import { roomService, staffService } from '../services/bookingService';
import { addDays, peso, todayInManila } from '../services/format';
import { validateChange } from '../services/validation';
import InlineStatus from '../components/InlineStatus';

/**
 * Change the dates or room of a CONFIRMED booking on one form (FR-018). The server checks the overlap rule
 * again and recalculates the total: same room type keeps the booking's own rate, another type takes its current
 * rate (Q17). All active rooms are listed; a room that is taken for the new dates is refused with a clear message.
 */
export default function ChangeStayForm({ booking, onSaved, disabled, savedMessage }) {
  const today = todayInManila();
  const [rooms, setRooms] = useState([]);
  const [form, setForm] = useState({ roomId: String(booking.roomId), checkIn: booking.checkIn, checkOut: booking.checkOut });
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => { roomService.list().then(setRooms).catch((e) => setMessage(e.message)); }, []);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });
  const unchanged = form.roomId === String(booking.roomId) && form.checkIn === booking.checkIn && form.checkOut === booking.checkOut;

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage('');
    const errs = validateChange(booking.checkIn, form, today);
    if (!form.roomId) errs.roomId = 'Choose a room.';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
      const updated = await staffService.change(booking.id, { roomId: Number(form.roomId), checkIn: form.checkIn, checkOut: form.checkOut });
      await onSaved?.(updated);
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form-grid" onSubmit={onSubmit} noValidate aria-label="Change dates or room">
      {message && <p className="alert full">{message}</p>}
      <FormField label="Check-in date" name="checkIn" type="date" min={booking.checkIn < today ? booking.checkIn : today}
        value={form.checkIn} onChange={onChange} error={errors.checkIn}
        hint={booking.checkIn < today ? 'A late arrival keeps its check-in date; a new check-in date must be today or later.' : undefined} />
      <FormField label="Check-out date" name="checkOut" type="date" min={addDays(form.checkIn || today, 1)} value={form.checkOut} onChange={onChange} error={errors.checkOut} />
      <div className="field full">
        <label htmlFor="change-room">Room</label>
        <select id="change-room" name="roomId" value={form.roomId} onChange={onChange} aria-invalid={!!errors.roomId}>
          {rooms.map((r) => (
            <option key={r.id} value={r.id}>
              Room {r.roomNumber}: {r.roomType.name}, {peso(r.roomType.nightlyRate)} per night{r.id === booking.roomId ? ' (current)' : ''}
            </option>
          ))}
        </select>
        {errors.roomId && <small className="error">{errors.roomId}</small>}
      </div>
      <div className="submit-row">
        <button type="submit" disabled={busy || disabled || unchanged}>{busy ? 'Saving...' : 'Save change'}</button>
        <InlineStatus>{savedMessage}</InlineStatus>
      </div>
    </form>
  );
}
