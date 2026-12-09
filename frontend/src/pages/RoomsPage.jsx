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
  { icon: 'calendar', title: 'Pick your dates', line: 'Choose check-in and check-out.' },
  { icon: 'send', title: 'Send a request', line: 'Takes about a minute.' },
  { icon: 'checkCircle', title: 'We confirm', line: 'The front desk reviews your request.' },
  { icon: 'wallet', title: 'Pay on arrival', line: 'Cash or GCash at the front desk.' },
];

// About section: three plain facts about the place, no ratings or numbers.
const FEATURES = [
  { icon: 'bed', title: 'Clean, quiet rooms', line: 'See every room and its nightly rate above.' },
  { icon: 'smile', title: 'Friendly front desk', line: 'The front desk confirms your request and checks you in.' },
  { icon: 'wallet', title: 'Simple booking, pay at the desk', line: 'Request online, then pay in cash or GCash when you arrive.' },
];

// Room photo by room type name (case-insensitive, contains); /photos/hero.jpg if the photo fails to load.
const FALLBACK_PHOTO = '/photos/hero.jpg';
const photoFor = (typeName = '') => {
  const name = typeName.toLowerCase();
  if (name.includes('standard')) return '/photos/rooms/standard.jpg';
  if (name.includes('deluxe')) return '/photos/rooms/deluxe.jpg';
  if (name.includes('suite')) return '/photos/rooms/suite.jpg';
  return '/photos/rooms/default.jpg';
};
const photoFallback = (e) => {
  if (e.currentTarget.dataset.fallback) return;
  e.currentTarget.dataset.fallback = 'true';
  e.currentTarget.src = FALLBACK_PHOTO;
};
const toTop = () => {
  const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  window.scrollTo({ top: 0, behavior: reduce ? 'auto' : 'smooth' });
};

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
      <article key={r.id} className={booked ? 'room-card big photo-card is-booked' : 'room-card big photo-card'} data-reveal>
        <div className="room-photo">
          <img src={photoFor(r.roomType.name)} alt={`Room ${r.roomNumber}, ${r.roomType.name}`} loading="lazy"
            width="640" height="400" onError={photoFallback} />
          {known && (
            <span className={booked ? 'avail-badge booked' : 'avail-badge free'}>
              {booked ? 'Booked' : 'Available'}<span className="sr-only"> for the dates shown</span>
            </span>
          )}
        </div>
        <div className="room-card-title">
          <p className="room-no">Room {r.roomNumber}</p>
          <h3 className="type-name">{r.roomType.name}</h3>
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
        </div>
      </section>
      {/* Rooms zone: its own background eases from pale pandan (under the hero) to cream and back. */}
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
                <div key={i} className="room-card big photo-card skeleton" aria-hidden="true">
                  <div className="sk sk-photo" /><div className="sk sk-head" /><div className="sk sk-line" /><div className="sk sk-line short" /><div className="sk sk-price" />
                </div>
              ))}
            </div>
          ) : rooms.length === 0 ? <p className="empty">No rooms are listed yet.</p> : (
            <div className="room-grid">{rooms.map(roomCard)}</div>
          )}
        </section>

        {/* How booking works: the four steps light up one after another (off under reduced motion). */}
        <section className="how-steps" aria-labelledby="how-title">
          <p className="eyebrow">How booking works</p>
          <h2 className="section-title" id="how-title">Book in 4 easy steps</h2>
          <ol className="steps-flow">
            {STEPS.map((s, i) => (
              <li key={s.title} className="step-card" style={{ '--i': i }}>
                <span className="step-icon" aria-hidden="true"><Icon name={s.icon} /></span>
                <span className="step-num">Step {i + 1}</span>
                <h3 className="step-title">{s.title}</h3>
                <p className="step-line">{s.line}</p>
              </li>
            ))}
          </ol>
          <a className="button-link steps-cta" href="#check-availability">Check availability</a>
        </section>

        <section className="about" id="about" aria-labelledby="about-title">
          <div className="about-intro">
            <h2 className="section-title" id="about-title">About AJ Apartelle</h2>
            <p>We&apos;re a small, family-run apartelle with clean, quiet rooms.</p>
          </div>
          <ul className="feature-list">
            {FEATURES.map((f) => (
              <li key={f.title} className="feature-card">
                <span className="feature-icon" aria-hidden="true"><Icon name={f.icon} /></span>
                <h3>{f.title}</h3>
                <p>{f.line}</p>
              </li>
            ))}
          </ul>
        </section>
      </div>

      {/* Phone and email are demo values for the front desk. */}
      <footer className="site-footer">
        <div className="footer-brand">
          <Link to="/" className="brand" aria-label="AJ Apartelle home" onClick={toTop}><Logo size={36} /><span className="wordmark">AJ Apartelle</span></Link>
          <p className="footer-tagline">A small, family-run apartelle with clean, quiet rooms.</p>
        </div>
        <nav aria-labelledby="footer-links-title" className="footer-col">
          <h2 className="footer-title" id="footer-links-title">Quick links</h2>
          <ul className="footer-links">
            <li><Link to="/" onClick={toTop}>Home</Link></li>
            <li><a href="/#about">About</a></li>
            <li><a href="/#contact">Contact</a></li>
          </ul>
        </nav>
        <section className="footer-col" id="contact" aria-labelledby="contact-title">
          <h2 className="footer-title" id="contact-title">Contact us</h2>
          <ul className="footer-links contact-links">
            <li><a href="tel:+639171234567"><Icon name="phone" />0917 123 4567</a></li>
            <li><a href="mailto:frontdesk@ajapartelle.test"><Icon name="mail" />frontdesk@ajapartelle.test</a></li>
          </ul>
          <p className="footer-pay">Payments at the front desk in cash or GCash.</p>
        </section>
        <p className="copyright">© 2026 AJ Apartelle</p>
      </footer>
    </>
  );
}
