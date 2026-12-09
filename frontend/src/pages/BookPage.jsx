import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import FormField from '../components/FormField';
import Icon from '../components/Icon';
import { useAuth } from '../context/AuthContext';
import { bookingService, roomService } from '../services/bookingService';
import { addDays, formatDate, formatDateTime, peso, todayInManila } from '../services/format';
import { validateGuestDetails, validateStay } from '../services/validation';

const STEP_TITLE = { 1: 'Choose room and dates', 2: 'Your details', 3: 'Review and submit' };

// NFR-21 (RA 10173): only name, email and mobile number are collected; the notice is shown before submission;
// personal data is visible only to staff and the owner. The calendar sentence (FR-050) is added with FR-047.
const PRIVACY_NOTICE = [
  'We collect only your name, email address and mobile number. We use them to handle your booking and to contact you about it.',
  'Only AJ Apartelle staff and the owner can see your details.',
  'Your personal data is handled under the Data Privacy Act of 2012 (Republic Act No. 10173).',
  'You can update your name and mobile number anytime in My Profile.',
];

/**
 * Guest booking request in three steps after sign-in (FR-006):
 * (1) room and dates, (2) name and mobile number with the privacy notice (FR-007, NFR-21), (3) review and submit.
 * Coming from "Book this room" on the room list, step 1 is already done and the page opens at step 2.
 */
export default function BookPage() {
  const { user } = useAuth();
  const [params] = useSearchParams();
  const today = todayInManila();
  const [step, setStep] = useState(0); // 0 while the chosen room is being checked
  const [stay, setStay] = useState({
    checkIn: params.get('checkIn') || addDays(today, 1),
    checkOut: params.get('checkOut') || addDays(today, 2),
  });
  const [roomId, setRoomId] = useState(Number(params.get('roomId')) || null);
  const [offer, setOffer] = useState(null);
  const [details, setDetails] = useState({ guestName: user.fullName || '', guestMobile: user.mobileNumber || '' });
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const [booked, setBooked] = useState(null);
  // The room picked before the dates changed (kept if still free after the next search), and the note about it.
  const [picked, setPicked] = useState(null);
  const [roomNote, setRoomNote] = useState(null);

  const room = offer?.rooms.find((r) => r.id === roomId);

  const search = async (dates) => {
    const errs = validateStay(dates, today, { online: true });
    setErrors(errs);
    if (Object.keys(errs).length) return null;
    try {
      const res = await roomService.availability(dates.checkIn, dates.checkOut);
      setOffer(res);
      return res;
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
      return null;
    }
  };

  // Arriving with a room and dates from the room list: check they are still free, then go to step 2.
  useEffect(() => {
    (async () => {
      if (roomId && params.get('checkIn') && params.get('checkOut')) {
        const res = await search(stay);
        if (res?.rooms.some((r) => r.id === roomId)) { setStep(2); return; }
        if (res) setMessage('That room is no longer free for these dates. Please choose another room or other dates.');
        setRoomId(null);
      }
      setStep(1);
    })();
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  // Changing the dates hides the old list until the next search; the chosen room is remembered, not cleared.
  const onDateChange = (e) => {
    if (room) setPicked({ id: room.id, roomNumber: room.roomNumber });
    setStay({ ...stay, [e.target.name]: e.target.value });
    setOffer(null);
    setRoomNote(null);
  };

  const onSearch = async (e) => {
    e.preventDefault();
    setMessage('');
    setRoomNote(null);
    const res = await search(stay);
    if (!res || !roomId) return;
    const still = res.rooms.find((r) => r.id === roomId);
    const number = still?.roomNumber || picked?.roomNumber;
    if (still) {
      setRoomNote({ ok: true, text: `Room ${number} is still free for these dates. New total ${peso(still.totalAmount)}.` });
    } else {
      setRoomId(null);
      setRoomNote({ ok: false, text: `Room ${number} is not free for these dates. Choose another room or other dates.` });
    }
    setPicked(null);
  };

  // Step 2 and 3: back to step 1 with the same dates and room, to pick other dates.
  const changeDates = () => { setErrors({}); setMessage(''); setRoomNote(null); setStep(1); };

  const toDetails = () => {
    if (!room) { setErrors({ roomId: 'Choose a room.' }); return; }
    setErrors({});
    setMessage('');
    setStep(2);
  };

  const toReview = (e) => {
    e.preventDefault();
    const errs = validateGuestDetails(details);
    setErrors(errs);
    if (!Object.keys(errs).length) setStep(3);
  };

  const submit = async () => {
    setBusy(true);
    setMessage('');
    try {
      setBooked(await bookingService.create({
        roomId, checkIn: offer.checkIn, checkOut: offer.checkOut,
        guestName: details.guestName.trim(), guestMobile: details.guestMobile.trim(),
      }));
    } catch (err) {
      const fields = err.fieldErrors || {};
      setErrors(fields);
      setMessage(err.message);
      if (err.code === 'ROOM_NOT_AVAILABLE' || err.code === 'ROOM_NOT_FOUND' || fields.checkIn || fields.checkOut || fields.roomId) {
        setRoomId(null);
        await search(stay);
        setStep(1);
      } else if (fields.guestName || fields.guestMobile) {
        setStep(2);
      }
    } finally {
      setBusy(false);
    }
  };

  if (booked) {
    return (
      <>
        <div className="page-head display"><div><h1>Booking request sent</h1></div></div>
        <section className="card done-panel">
          <p className="success" role="status">Your booking reference is <strong>{booked.reference}</strong>.</p>
          <p>The front desk will confirm or decline your request by {formatDateTime(booked.expiresAt)}.
            If they don&apos;t answer by then, the request expires and the room is released.</p>
          <dl>
            <dt>Room</dt><dd>{booked.roomNumber} ({booked.roomTypeName})</dd>
            <dt>Dates</dt><dd>{formatDate(booked.checkIn)} to {formatDate(booked.checkOut)} ({booked.nights} {booked.nights === 1 ? 'night' : 'nights'})</dd>
            <dt>Total</dt><dd>{peso(booked.totalAmount)}, paid at the front desk</dd>
            <dt>Status</dt><dd><span className="chip" data-status="PENDING">Waiting for confirmation</span></dd>
          </dl>
          <div className="actions"><Link className="button-link" to="/guest">See my bookings</Link></div>
        </section>
      </>
    );
  }

  if (step === 0) return <p className="loading">Loading...</p>;

  const stepState = (n) => (n < step ? 'done' : n === step ? 'current' : 'todo');

  // Room and dates box on steps 2 and 3, with a way back to step 1 to change the dates.
  const summary = room && (
    <div className="summary">
      <span className="room-tag sm" aria-hidden="true">{room.roomNumber}</span>
      <div>
        <p><strong>Room {room.roomNumber} ({room.roomType.name})</strong></p>
        <p className="meta">{formatDate(offer.checkIn)} to {formatDate(offer.checkOut)}</p>
      </div>
      <button type="button" className="ghost change-dates" onClick={changeDates} disabled={busy}><Icon name="calendar" />Change dates</button>
    </div>
  );

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Request a booking</h1>
          <p className="meta">Step {step} of 3: {STEP_TITLE[step]}</p>
        </div>
      </div>
      <ol className="steps" aria-label="Booking steps">
        {[1, 2, 3].map((n) => (
          <li key={n} data-state={stepState(n)} aria-current={n === step ? 'step' : undefined}>
            {n < step ? (
              <button type="button" className="step-back" onClick={() => { setErrors({}); setMessage(''); setRoomNote(null); setStep(n); }} disabled={busy}
                aria-label={`Go back to step ${n}: ${STEP_TITLE[n]}`}>{STEP_TITLE[n]}</button>
            ) : STEP_TITLE[n]}
          </li>
        ))}
      </ol>
      {message && <p className="alert">{message}</p>}

      {step === 1 && (
        <section className="card">
          <form onSubmit={onSearch} noValidate>
            {/* Labels on one line, inputs and button level; the same-day hint is one line under the whole row. */}
            <div className="date-row">
              <FormField label="Check-in date" name="checkIn" type="date" min={addDays(today, 1)} value={stay.checkIn} onChange={onDateChange} error={errors.checkIn}
                {...(errors.checkIn ? {} : { 'aria-describedby': 'stay-hint' })} />
              <FormField label="Check-out date" name="checkOut" type="date" min={addDays(stay.checkIn || today, 1)} value={stay.checkOut} onChange={onDateChange} error={errors.checkOut} />
              <button type="submit">Show free rooms</button>
            </div>
            <p className="hint date-hint" id="stay-hint">Same-day stays: please call the front desk or walk in.</p>
          </form>
          {roomNote && <p className={roomNote.ok ? 'success room-note' : 'alert room-note'} role="status">{roomNote.text}</p>}
          {offer && (offer.rooms.length === 0 ? <p className="empty room-pick">No rooms are free for these dates. Please try other dates.</p> : (
            <fieldset className="room-pick">
              <legend>Free rooms for {offer.nights} {offer.nights === 1 ? 'night' : 'nights'}</legend>
              <div className="room-options">
                {offer.rooms.map((r) => (
                  <label key={r.id} className="room-option">
                    <input type="radio" name="roomId" checked={roomId === r.id} onChange={() => setRoomId(r.id)} />
                    <span className="room-tag sm" aria-hidden="true">{r.roomNumber}</span>
                    <span className="opt-body">
                      <span className="opt-title">Room {r.roomNumber}: {r.roomType.name}</span>
                      <span className="opt-meta">Up to {r.roomType.capacity} guests, {peso(r.roomType.nightlyRate)} / night</span>
                      <span className="opt-total">Total {peso(r.totalAmount)}</span>
                    </span>
                  </label>
                ))}
              </div>
              {errors.roomId && <small className="error">{errors.roomId}</small>}
            </fieldset>
          ))}
          <div className="wizard-foot end">
            <button type="button" onClick={toDetails} disabled={!room}>Continue</button>
          </div>
        </section>
      )}

      {step === 2 && (
        <form className="card" onSubmit={toReview} noValidate>
          <div className="cols-2 flush">
            <div className="form-stack">
              {summary}
              <FormField label="Full name" name="guestName" value={details.guestName} onChange={(e) => setDetails({ ...details, guestName: e.target.value })}
                error={errors.guestName} autoComplete="name" />
              <FormField label="Mobile number" name="guestMobile" value={details.guestMobile} onChange={(e) => setDetails({ ...details, guestMobile: e.target.value })}
                error={errors.guestMobile} hint="11 digits, starting with 09. We text your booking updates here." inputMode="numeric" maxLength={11} />
            </div>
            <section className="card muted privacy" aria-label="Privacy notice">
              <h2 className="card-title">Privacy notice</h2>
              {PRIVACY_NOTICE.map((p) => <p key={p}>{p}</p>)}
            </section>
          </div>
          <div className="wizard-foot">
            <button type="button" className="ghost" onClick={() => setStep(1)}>Back</button>
            <button type="submit">Continue</button>
          </div>
        </form>
      )}

      {step === 3 && (
        <section className="card">
          {summary}
          <div className="cols-2 flush">
            <dl>
              <dt>Room</dt><dd>{room.roomNumber} ({room.roomType.name}, up to {room.roomType.capacity} guests)</dd>
              <dt>Check-in</dt><dd>{formatDate(offer.checkIn)}</dd>
              <dt>Check-out</dt><dd>{formatDate(offer.checkOut)}</dd>
              <dt>Nights</dt><dd>{offer.nights}</dd>
              <dt>Rate</dt><dd>{peso(room.roomType.nightlyRate)} / night</dd>
            </dl>
            <dl>
              <dt>Name</dt><dd>{details.guestName.trim()}</dd>
              <dt>Mobile number</dt><dd>{details.guestMobile.trim()}</dd>
              <dt>Total</dt><dd><span className="total">{peso(room.totalAmount)}</span><br /><small>Paid at the front desk</small></dd>
            </dl>
          </div>
          <p className="note-line">Your request will wait for the front desk to confirm it.</p>
          <div className="wizard-foot">
            <button type="button" className="ghost" onClick={() => setStep(2)} disabled={busy}>Back</button>
            <button type="button" onClick={submit} disabled={busy} aria-busy={busy}>{busy ? 'Sending...' : 'Submit booking request'}</button>
          </div>
        </section>
      )}
    </>
  );
}
