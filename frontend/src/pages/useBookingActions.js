import { useState } from 'react';
import { staffService } from '../services/bookingService';
import { formatDate, peso } from '../services/format';
import { askConfirm } from '../components/ConfirmDialog';

/**
 * Front-desk actions shared by the Today screen and the booking page, each in as few taps as possible (SO2):
 * confirm and decline are one tap (FR-015, FR-016); check-in is tap + confirm (FR-022); check-out is one tap,
 * or tap + "Check out anyway" when there is an unpaid balance (FR-023, FR-024); cancel needs a reason (FR-019).
 */
export default function useBookingActions(onDone) {
  const [busyId, setBusyId] = useState(null);
  const [message, setMessage] = useState('');
  const [notice, setNotice] = useState('');
  // The booking whose check-out stopped on an unpaid balance: { booking, balance }.
  const [unpaid, setUnpaid] = useState(null);

  const run = async (booking, call, success) => {
    setMessage(''); setNotice('');
    setBusyId(booking.id);
    try {
      await call();
      setNotice(success);
      await onDone?.();
      return true;
    } catch (err) {
      if (err.code === 'UNPAID_BALANCE') {
        setUnpaid({ booking, balance: err.details.balance });
      } else {
        setMessage(err.message);
        await onDone?.();
      }
      return false;
    } finally {
      setBusyId(null);
    }
  };

  const who = (b) => `${b.guestName} (room ${b.roomNumber})`;

  return {
    busyId, message, notice, unpaid,
    confirm: (b) => run(b, () => staffService.confirm(b.id), `Booking ${b.reference} confirmed for ${who(b)}.`),
    decline: (b, reason) => run(b, () => staffService.decline(b.id, reason?.trim()), `Request ${b.reference} declined.`),
    // Check-in stays tap + confirm (FR-022); the confirm step is the in-app dialog instead of window.confirm.
    checkIn: async (b) => {
      const ok = await askConfirm({
        title: 'Check in guest?',
        message: `Check in ${who(b)}, ${formatDate(b.checkIn)} to ${formatDate(b.checkOut)}?`,
        confirmLabel: 'Check in',
      });
      if (!ok) return false;
      return run(b, () => staffService.checkIn(b.id), `${who(b)} is checked in. Room ${b.roomNumber} is now occupied.`);
    },
    checkOut: (b) => {
      setUnpaid(null);
      return run(b, () => staffService.checkOut(b.id), `${who(b)} is checked out. Room ${b.roomNumber} is ready for cleaning.`);
    },
    checkOutAnyway: () => {
      const { booking } = unpaid;
      setUnpaid(null);
      return run(booking, () => staffService.checkOut(booking.id, true),
        `${who(booking)} is checked out with ${peso(unpaid.balance)} unpaid. Room ${booking.roomNumber} is ready for cleaning.`);
    },
    dismissUnpaid: () => setUnpaid(null),
    // FR-024: the payment was saved from the warning; check out again (a partial payment warns with what is left).
    paidThenCheckOut: (b) => {
      setUnpaid(null);
      return run(b, () => staffService.checkOut(b.id), `Payment saved. ${who(b)} is checked out. Room ${b.roomNumber} is ready for cleaning.`);
    },
    cancel: (b, reason) => run(b, () => staffService.cancel(b.id, reason.trim()), `Booking ${b.reference} cancelled.`),
  };
}
