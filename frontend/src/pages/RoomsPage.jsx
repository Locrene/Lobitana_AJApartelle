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

/**
 * Public room list (FR-001) and availability search (FR-002, FR-003) with the total price (FR-005).
 * Choosing a room and dates here is step 1 of the guest booking (FR-006); "Book this room" opens step 2.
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

  // Only guests (or visitors who will sign in as guests) submit booking requests (Appendix F).
  const canBook = !user || user.role === 'GUEST';

  useEffect(() => {
    roomService.list().then(setRooms).catch((e) => setMessage(e.message));
  }, []);

  const onChange = (e) => { setDates({ ...dates, [e.target.name]: e.target.value }); setResult(null); };

  const onSearch = async (e) => {
    e.preventDefault();
    setMessage('');
    const errs = validateStay(dates, today);
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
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

  // Presentation only: fade cards in on scroll, and bring new search results into view below the hero.
  useReveal([rooms, result]);
  const resultRef = useRef(null);
  useEffect(() => {
    if (!result || !resultRef.current) return;
    const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    resultRef.current.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'start' });
  }, [result]);

  const card = (r, children) => (
    <article key={r.id} className="room-card big" data-reveal>
      <div className="room-card-head">
        <span className="room-tag" aria-hidden="true">{r.roomNumber}</span>
        <div>
          <p className="room-no">Room {r.roomNumber}</p>
          <h3 className="type-name">{r.roomType.name}</h3>
        </div>
      </div>
      {children}
    </article>
  );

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

      {result && (
        <section className="rooms-section results" aria-labelledby="free-rooms" ref={resultRef}>
          <h2 className="card-title" id="free-rooms">
            Free from {formatDate(result.checkIn)} to {formatDate(result.checkOut)} ({result.nights} {result.nights === 1 ? 'night' : 'nights'})
            <span className="count">{result.rooms.length}</span>
          </h2>
          {sameDay && canBook && (
            <p className="hint lead-note">Same-day stays can&apos;t be requested online. Please call the front desk or walk in.</p>
          )}
          {result.rooms.length === 0 ? <p className="empty">No rooms are free for these dates. Please try other dates.</p> : (
            <div className="room-grid">
              {result.rooms.map((r) => card(r, (
                <>
                  <div className="room-facts"><span>Up to <strong>{r.roomType.capacity}</strong> guests</span><span><strong>{peso(r.roomType.nightlyRate)}</strong> per night</span></div>
                  {r.roomType.description && <p className="desc">{r.roomType.description}</p>}
                  <div className="price">
                    <span className="per">Total for {result.nights} {result.nights === 1 ? 'night' : 'nights'}</span>
                    <span className="amount">{peso(r.totalAmount)}</span>
                  </div>
                  {canBook && <button type="button" disabled={sameDay} onClick={() => book(r)}>Book this room</button>}
                </>
              )))}
            </div>
          )}
        </section>
      )}

      <section className="rooms-section" aria-labelledby="all-rooms">
        <h2 className="section-title" id="all-rooms" data-reveal>All rooms{rooms && <span className="count">{rooms.length}</span>}</h2>
        {!rooms ? <p className="loading">Loading...</p> : rooms.length === 0 ? <p className="empty">No rooms are listed yet.</p> : (
          <div className="room-grid">
            {rooms.map((r) => card(r, (
              <>
                <div className="room-facts"><span>Up to <strong>{r.roomType.capacity}</strong> guests</span></div>
                {r.roomType.description && <p className="desc">{r.roomType.description}</p>}
                <div className="price">
                  <span className="per">Per night</span>
                  <span className="amount">{peso(r.roomType.nightlyRate)}</span>
                </div>
              </>
            )))}
          </div>
        )}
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
        <div className="brand"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></div>
        <nav aria-label="Footer" className="footer-links">
          {user
            ? <Link to="/guest">My Bookings</Link>
            : <><Link to="/login">Log in</Link><Link to="/register">Register</Link></>}
        </nav>
        <p className="copyright">© AJ Apartelle</p>
      </footer>
    </>
  );
}
