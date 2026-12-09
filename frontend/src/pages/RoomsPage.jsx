import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import FormField from '../components/FormField';
import Logo from '../components/Logo';
import Icon from '../components/Icon';
import useReveal from '../components/useReveal';
import { useAuth } from '../context/AuthContext';
import { roomService } from '../services/bookingService';
import { addDays, formatDate, peso, todayInManila } from '../services/format';
import { validateStay } from '../services/validation';

// How a booking works, in the order a guest meets it (FR-006 request, FR-015 confirmation, FR-027 payment at the desk).
const STEPS = [
  'Pick your dates',
  'Send a booking request',
  'The front desk confirms',
  'Pay at the front desk in cash or GCash',
];

/**
 * Public home: room list (FR-001) with availability for chosen dates (FR-002, FR-003) and the stay total (FR-005).
 * Every room card says whether it is Available or Booked for the dates shown (checked on load for tomorrow to the
 * day after, and again on each search). Choosing a room is step 1 of the guest booking (FR-006); "Book this room"
 * opens step 2. Only Available/Booked for the dates is shown to the public, never housekeeping status.
 */
export default function RoomsPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const today = todayInManila();
  const [rooms, setRooms] = useState(null);
  const [dates, setDates] = useState({ checkIn: addDays(today, 1), checkOut: addDays(today, 2) });
  const [errors, setErrors] = useState({});
  const [result, setResult] = useState(null);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const searched = useRef(false);

  // Only guests (or visitors who will sign in as guests) submit booking requests (Appendix F).
  const canBook = !user || user.role === 'GUEST';

  useEffect(() => {
    roomService.list().then(setRooms).catch((e) => setMessage(e.message));
    // Availability for the default dates, so each card can show Available or Booked straight away.
    roomService.availability(addDays(today, 1), addDays(today, 2)).then(setResult).catch(() => {});
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  // Changing the dates does not clear the badges: they keep saying which dates they are for until the next search.
  const onChange = (e) => setDates({ ...dates, [e.target.name]: e.target.value });

  const onSearch = async (e) => {
    e.preventDefault();
    setMessage('');
    const errs = validateStay(dates, today);
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
      searched.current = true;
      setResult(await roomService.availability(dates.checkIn, dates.checkOut));
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  };

  const book = (room) => {
    navigate(`/book?${new URLSearchParams({ roomId: room.id, checkIn: result.checkIn, checkOut: result.checkOut })}`);
  };

  const sameDay = result && result.checkIn === today;
  const offers = new Map((result?.rooms || []).map((r) => [r.id, r]));
  const freeCount = rooms && result ? rooms.filter((r) => offers.has(r.id)).length : null;
  const nightsText = (n) => `${n} ${n === 1 ? 'night' : 'nights'}`;

  // Presentation only: fade cards in on scroll, and bring the list into view after a search.
  useReveal([rooms, result]);
  const listRef = useRef(null);
  useEffect(() => {
    if (!result || !searched.current || !listRef.current) return;
    const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    listRef.current.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
  }, [result]);

  const roomCard = (r) => {
    const offer = offers.get(r.id);
    const known = !!result;
    const booked = known && !offer;
    return (
      <article key={r.id} className={booked ? 'room-card big is-booked' : 'room-card big'} data-reveal>
        <div className="room-card-head">
          <span className="room-tag" aria-hidden="true">{r.roomNumber}</span>
          <div className="room-card-title">
            <p className="room-no">Room {r.roomNumber}</p>
            <h3 className="type-name">{r.roomType.name}</h3>
          </div>
          {known && (
            <span className={booked ? 'avail-badge booked' : 'avail-badge free'}>
              {booked ? 'Booked' : 'Available'}<span className="sr-only"> for the dates shown</span>
            </span>
          )}
        </div>
        <div className="room-facts"><span>Up to <strong>{r.roomType.capacity}</strong> guests</span></div>
        {r.roomType.description && <p className="desc">{r.roomType.description}</p>}
        <div className="price">
          <span className="rate"><span className="amount">{peso(r.roomType.nightlyRate)}</span><span className="per"> / night</span></span>
          {offer && <span className="stay-total">Total {peso(offer.totalAmount)} for {nightsText(result.nights)}</span>}
        </div>
        {booked && <p className="booked-note">Booked for these dates. Try other dates.</p>}
        {offer && canBook && <button type="button" disabled={sameDay} onClick={() => book(r)}>Book this room</button>}
      </article>
    );
  };

  return (
    <>
      <section className="rooms-hero" aria-labelledby="rooms-title">
        <div className="rooms-hero-inner">
          <h1 id="rooms-title" className="hero-title"><span>Rooms at</span> <span>AJ Apartelle</span></h1>
          <p className="hero-sub">Choose your dates to see which rooms are free.</p>
          <form className="hero-search" id="check-availability" onSubmit={onSearch} noValidate aria-label="Check availability">
            <div className="filter-bar">
              <FormField label="Check-in date" name="checkIn" type="date" min={today} value={dates.checkIn} onChange={onChange} error={errors.checkIn} />
              <FormField label="Check-out date" name="checkOut" type="date" min={addDays(dates.checkIn || today, 1)} value={dates.checkOut} onChange={onChange} error={errors.checkOut} />
              <button type="submit" disabled={busy}>{busy ? 'Checking...' : 'Show free rooms'}</button>
            </div>
          </form>
          <a className="hero-link" href="#all-rooms">See rooms<Icon name="chevron" /></a>
        </div>
      </section>
      {/* Rooms zone: its own background eases from pale pandan (under the hero) to cream and back (above the band). */}
      <div className="rooms-zone">
        {message && <p className="alert">{message}</p>}

        <section className="rooms-section" aria-labelledby="all-rooms" ref={listRef}>
          <div className="rooms-head" data-reveal>
            <h2 className="section-title" id="all-rooms">All rooms{rooms && <span className="count">{rooms.length}</span>}</h2>
            {result && (
              <p className="avail-for" aria-live="polite">
                Availability for <strong>{formatDate(result.checkIn)}</strong> to <strong>{formatDate(result.checkOut)}</strong>
                {' '}({nightsText(result.nights)}){freeCount !== null && <> · {freeCount} available</>}
              </p>
            )}
          </div>
          {sameDay && canBook && (
            <p className="hint lead-note">Same-day stays can&apos;t be requested online. Please call the front desk or walk in.</p>
          )}
          {!rooms ? (
            <div className="room-grid" aria-busy="true" aria-label="Loading rooms">
              {[0, 1, 2].map((i) => (
                <div key={i} className="room-card big skeleton" aria-hidden="true">
                  <div className="sk sk-head" /><div className="sk sk-line" /><div className="sk sk-line short" /><div className="sk sk-price" />
                </div>
              ))}
            </div>
          ) : rooms.length === 0 ? <p className="empty">No rooms are listed yet.</p> : (
            <div className="room-grid">{rooms.map(roomCard)}</div>
          )}
        </section>

        <section className="how-steps" aria-labelledby="how-title">
          <h2 className="section-title" id="how-title">How booking works</h2>
          <ol className="steps-strip">
            {STEPS.map((s, i) => (
              <li key={s}><span className="step-num" aria-hidden="true">{i + 1}</span><span>{s}</span></li>
            ))}
          </ol>
        </section>
      </div>

      {/* Photo feature: the band photo (/photos/band.jpg) over the key-tag weave. The line repeats our own welcome text. */}
      <section className="photo-feature" aria-labelledby="stay-title" data-reveal>
        <div className="photo-feature-inner">
          <h2 id="stay-title" className="hero-title"><span>Family-run</span></h2>
          <p className="hero-sub">We&apos;re a small, family-run apartelle with clean, quiet rooms.</p>
          <a className="button-link on-dark" href="#check-availability">Book a room</a>
        </div>
      </section>

      <footer className="site-footer">
        <div className="footer-brand">
          <Link to="/" className="brand" aria-label="AJ Apartelle home"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></Link>
          <p className="footer-tagline">A small, family-run apartelle with clean, quiet rooms.</p>
        </div>
        <nav aria-label="Footer" className="footer-links">
          <a href="#all-rooms">Rooms</a>
          <a href="#check-availability">Check availability</a>
          {user?.role === 'GUEST' && <Link to="/guest">My Bookings</Link>}
        </nav>
        <div className="footer-note">
          <p>Payments are made at the front desk in cash or GCash.</p>
          <p className="copyright">© 2026 AJ Apartelle</p>
        </div>
      </footer>
    </>
  );
}
