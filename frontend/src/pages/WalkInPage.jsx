import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import FormField from '../components/FormField';
import { roomService, staffService } from '../services/bookingService';
import { addDays, peso, todayInManila } from '../services/format';
import { validateGuestDetails, validateStay } from '../services/validation';
import InlineStatus from '../components/InlineStatus';

/**
 * Walk-in or phone booking on one form (FR-017): source, dates, room, guest name and mobile number.
 * Free rooms load by themselves when the dates change, so the task is: open this page, fill in, Save.
 * Saved directly as CONFIRMED; the overlap rule still applies (FR-009).
 */
export default function WalkInPage() {
  const today = todayInManila();
  const empty = { source: 'WALK_IN', checkIn: today, checkOut: addDays(today, 1), roomId: '', guestName: '', guestMobile: '' };
  const [form, setForm] = useState(empty);
  const [offer, setOffer] = useState(null);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [saved, setSaved] = useState(null);
  const [busy, setBusy] = useState(false);

  // Free rooms for the chosen dates (FR-002), refreshed whenever the dates change.
  useEffect(() => {
    const dateErrors = validateStay(form, today);
    setOffer(null);
    if (Object.keys(dateErrors).length) { setErrors((e) => ({ ...e, ...dateErrors })); return undefined; }
    setErrors((e) => ({ ...e, checkIn: undefined, checkOut: undefined }));
    let stale = false;
    roomService.availability(form.checkIn, form.checkOut)
      .then((res) => { if (!stale) setOffer(res); })
      .catch((err) => { if (!stale) { setErrors((e) => ({ ...e, ...(err.fieldErrors || {}) })); setMessage(err.message); } });
    return () => { stale = true; };
  }, [form.checkIn, form.checkOut]); // eslint-disable-line react-hooks/exhaustive-deps

  const onChange = (e) => {
    const next = { ...form, [e.target.name]: e.target.value };
    if (e.target.name === 'checkIn' || e.target.name === 'checkOut') next.roomId = '';
    setForm(next);
  };

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage(''); setSaved(null);
    const errs = { ...validateStay(form, today), ...validateGuestDetails(form) };
    if (!form.roomId) errs.roomId = 'Choose a room.';
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
      setSaved(await staffService.walkIn({
        source: form.source, roomId: Number(form.roomId), checkIn: form.checkIn, checkOut: form.checkOut,
        guestName: form.guestName.trim(), guestMobile: form.guestMobile.trim(),
      }));
      setForm(empty);
      // Re-check free rooms (FR-002): with the same default dates the effect above does not re-run, so the room just booked would stay listed.
      roomService.availability(empty.checkIn, empty.checkOut).then(setOffer).catch(() => {});
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
      if (err.code === 'ROOM_NOT_AVAILABLE' || err.code === 'ROOM_NOT_FOUND') {
        setForm({ ...form, roomId: '' });
        roomService.availability(form.checkIn, form.checkOut).then(setOffer).catch(() => {});
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="page-head display">
        <div>
          <nav className="crumbs" aria-label="Back to"><Link to="/staff">Today</Link><span aria-hidden="true">·</span><Link to="/staff/bookings">Bookings</Link></nav>
          <h1>Walk-in or phone booking</h1>
          <p className="meta">Saved as confirmed. The guest needs no account.</p>
        </div>
      </div>
      {message && <p className="alert">{message}</p>}
      <form className="card walkin" onSubmit={onSubmit} noValidate aria-label="Walk-in or phone booking">
        <div className="walkin-grid">
          <fieldset className="choices span-all">
            <legend>Booked by</legend>
            <label className="choice"><input type="radio" name="source" value="WALK_IN" checked={form.source === 'WALK_IN'} onChange={onChange} /> Walk-in</label>
            <label className="choice"><input type="radio" name="source" value="PHONE" checked={form.source === 'PHONE'} onChange={onChange} /> Phone</label>
          </fieldset>
          <h2 className="section-label span-all">Stay</h2>
          <FormField label="Check-in date" name="checkIn" type="date" min={today} value={form.checkIn} onChange={onChange} error={errors.checkIn} />
          <FormField label="Check-out date" name="checkOut" type="date" min={addDays(form.checkIn || today, 1)} value={form.checkOut} onChange={onChange} error={errors.checkOut} />
          <div className="field span-2">
            <label htmlFor="walkin-room">Room</label>
            <select id="walkin-room" name="roomId" value={form.roomId} onChange={onChange} aria-invalid={!!errors.roomId}>
              <option value="">{offer ? (offer.rooms.length ? 'Choose a free room' : 'No free rooms for these dates') : 'Checking free rooms...'}</option>
              {offer?.rooms.map((r) => (
                <option key={r.id} value={r.id}>Room {r.roomNumber}: {r.roomType.name}, {peso(r.totalAmount)} for {offer.nights} {offer.nights === 1 ? 'night' : 'nights'}</option>
              ))}
            </select>
            {errors.roomId && <small className="error">{errors.roomId}</small>}
          </div>
          <h2 className="section-label span-all">Guest</h2>
          <div className="span-2"><FormField label="Guest full name" name="guestName" value={form.guestName} onChange={onChange} error={errors.guestName} /></div>
          <div className="span-2"><FormField label="Guest mobile number" name="guestMobile" value={form.guestMobile} onChange={onChange} error={errors.guestMobile}
            hint="11 digits, starting with 09." inputMode="numeric" maxLength={11} /></div>
        </div>
        <div className="wizard-foot end">
          <InlineStatus>{saved && <>{saved.reference} saved, room {saved.roomNumber}.{' '}
            <Link to={`/staff/bookings/${saved.id}`}>Open booking</Link> or <Link to="/staff">go to Today</Link> to check in.</>}</InlineStatus>
          <button type="submit" disabled={busy}>{busy ? 'Saving...' : 'Save booking'}</button>
        </div>
      </form>
    </>
  );
}
