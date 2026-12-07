// Business dates and money are shown in Asia/Manila time and Philippine pesos.
const TZ = 'Asia/Manila';

/** Today's date in Manila as YYYY-MM-DD, the format of <input type="date"> and of the API. */
export function todayInManila() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: TZ, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
}

/** YYYY-MM-DD plus a number of days. */
export function addDays(isoDate, days) {
  const d = new Date(`${isoDate}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

export function nightsBetween(checkIn, checkOut) {
  return Math.round((new Date(`${checkOut}T00:00:00Z`) - new Date(`${checkIn}T00:00:00Z`)) / 86400000);
}

/** The Asia/Manila calendar date (YYYY-MM-DD) of an instant such as "2026-11-26T23:30:00Z". */
export function manilaDate(isoInstant) {
  if (!isoInstant) return '';
  return new Intl.DateTimeFormat('en-CA', { timeZone: TZ, year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date(isoInstant));
}

export function formatDate(isoDate) {
  if (!isoDate) return '';
  return new Intl.DateTimeFormat('en-PH', { timeZone: 'UTC', weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' })
    .format(new Date(`${isoDate}T00:00:00Z`));
}

export function formatDateTime(isoInstant) {
  if (!isoInstant) return '';
  return new Intl.DateTimeFormat('en-PH', { timeZone: TZ, month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit' })
    .format(new Date(isoInstant));
}

/** Time left before a pending request expires (FR-014), in plain words. */
export function timeLeft(isoInstant, now = new Date()) {
  const minutes = Math.floor((new Date(isoInstant) - now) / 60000);
  if (minutes < 1) return 'Expiring now';
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return `${h ? `${h} h ` : ''}${m} min left`;
}

export function peso(amount) {
  return new Intl.NumberFormat('en-PH', { style: 'currency', currency: 'PHP' }).format(Number(amount || 0));
}

// Google Calendar sync of one booking (FR-051), from GET /bookings/{id} calendarSync. Words first; colour only helps.
export const CALENDAR_SYNC_LABEL = {
  SYNCED: 'Calendar: synced',
  WAITING: 'Calendar: waiting to sync',
  RETRYING: 'Calendar: failed, will retry',
  FAILED: 'Calendar: failed, not retried (the owner can see it)',
  OFF: 'Calendar: sync is off on this server',
};

// Bookings that ended without a stay (Appendix C). Nothing is owed on them, whatever the balance the API reports
// (ISS-10); the balance itself is unchanged (FR-028) and refunds are out of scope (FR-064).
export const ENDED_WITHOUT_STAY = ['CANCELLED', 'DECLINED', 'EXPIRED'];

export function owesNothing(status) {
  return ENDED_WITHOUT_STAY.includes(status);
}

/** The balance as people read it: "Nothing owed" for a booking that ended without a stay, otherwise the amount. */
export function balanceText(booking) {
  return owesNothing(booking.status) ? 'Nothing owed' : peso(booking.balance);
}

// Plain-English labels for booking statuses (Appendix C).
export const STATUS_LABEL = {
  PENDING: 'Waiting for confirmation',
  CONFIRMED: 'Confirmed',
  DECLINED: 'Declined',
  EXPIRED: 'Expired',
  CANCELLED: 'Cancelled',
  CHECKED_IN: 'Checked in',
  CHECKED_OUT: 'Checked out',
};
