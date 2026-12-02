// Client-side validation mirrors the backend rules (the backend re-validates everything).
export const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
export const MOBILE_RE = /^09\d{9}$/;
export const PASSWORD_RE = /^(?=.*[A-Za-z])(?=.*\d).{8,}$/;
// bcrypt reads at most 72 bytes, and accented letters and emoji take 2 to 4 bytes each.
export const PASSWORD_MAX_BYTES = 72;

const PASSWORD_MESSAGE = 'Password must be at least 8 characters with at least one letter and one number.';
const PASSWORD_TOO_LONG = 'Password is too long. The limit is 72 bytes: 72 plain letters or numbers, fewer with accented letters or emoji.';

/** The problem with a new password, or null (FR-071, FR-073, FR-075). */
function newPasswordError(password = '') {
  if (new TextEncoder().encode(password).length > PASSWORD_MAX_BYTES) return PASSWORD_TOO_LONG;
  return PASSWORD_RE.test(password) ? null : PASSWORD_MESSAGE;
}

/** The editable profile fields (FR-072), also part of registration. */
export function validateProfile(f) {
  const e = {};
  const name = f.fullName?.trim() || '';
  if (name.length < 2) e.fullName = 'Full name is required (at least 2 characters).';
  else if (name.length > 100) e.fullName = 'Full name must be at most 100 characters.';
  if (!MOBILE_RE.test(f.mobileNumber || '')) e.mobileNumber = 'Mobile number must be in the format 09XXXXXXXXX (11 digits).';
  return e;
}

/**
 * Stay dates (FR-003): check-out after check-in, check-in not in the past (Manila).
 * Online requests must start tomorrow or later (Q1). At most 90 nights, at most one year ahead (Q12).
 */
export function validateStay({ checkIn, checkOut }, today, { online = false } = {}) {
  const e = {};
  if (!checkIn) e.checkIn = 'Choose a check-in date.';
  if (!checkOut) e.checkOut = 'Choose a check-out date.';
  if (e.checkIn || e.checkOut) return e;
  if (checkIn < today) e.checkIn = 'Check-in date cannot be in the past.';
  else if (online && checkIn === today) e.checkIn = "Same-day stays can't be requested online. Please call the front desk or walk in.";
  if (checkOut <= checkIn) e.checkOut = 'Check-out date must be later than the check-in date.';
  else if ((new Date(checkOut) - new Date(checkIn)) / 86400000 > 90) e.checkOut = 'A stay can be at most 90 nights.';
  return e;
}

/**
 * Changing a stay (FR-018): an unchanged check-in date may stay in the past (late arrival); a new check-in date
 * follows FR-003.
 */
export function validateChange(currentCheckIn, f, today) {
  if (f.checkIn && f.checkIn === currentCheckIn) {
    const e = {};
    if (!f.checkOut) e.checkOut = 'Choose a check-out date.';
    else if (f.checkOut <= f.checkIn) e.checkOut = 'Check-out date must be later than the check-in date.';
    else if ((new Date(f.checkOut) - new Date(f.checkIn)) / 86400000 > 90) e.checkOut = 'A stay can be at most 90 nights.';
    return e;
  }
  return validateStay(f, today);
}

/** Guest details on a booking request (FR-007): the same rules as the profile. */
export function validateGuestDetails(f) {
  const e = validateProfile({ fullName: f.guestName, mobileNumber: f.guestMobile });
  const out = {};
  if (e.fullName) out.guestName = e.fullName;
  if (e.mobileNumber) out.guestMobile = e.mobileNumber;
  return out;
}

/** Room type form (FR-060). */
export function validateRoomType(f) {
  const e = {};
  const name = f.name?.trim() || '';
  if (name.length < 2 || name.length > 50) e.name = 'Name must be 2 to 50 characters.';
  if ((f.description || '').length > 500) e.description = 'Description must be at most 500 characters.';
  const capacity = Number(f.capacity);
  if (!Number.isInteger(capacity) || capacity < 1 || capacity > 20) e.capacity = 'Capacity must be a whole number from 1 to 20.';
  if (!/^\d{1,6}(\.\d{1,2})?$/.test(String(f.nightlyRate).trim()) || Number(f.nightlyRate) < 1) {
    e.nightlyRate = 'Nightly rate must be at least 1.00 with at most 2 decimal places.';
  }
  return e;
}

/** Room form (FR-059). */
export function validateRoom(f) {
  const e = {};
  if (!/^[A-Za-z0-9-]{1,10}$/.test((f.roomNumber || '').trim())) e.roomNumber = 'Room number must be 1 to 10 letters, digits or dashes.';
  if (!f.roomTypeId) e.roomTypeId = 'Choose a room type.';
  return e;
}

const AMOUNT_RE = /^\d{1,8}(\.\d{1,2})?$/;

/** Payment form (FR-027, Q8). */
export function validatePayment(f) {
  const e = {};
  const amount = String(f.amount ?? '').trim();
  if (!AMOUNT_RE.test(amount) || Number(amount) <= 0) e.amount = 'Enter an amount above zero, with at most 2 decimal places.';
  else if (Number(amount) > 100000) e.amount = 'A single payment can be at most PHP 100,000.00. Record larger amounts as separate payments.';
  if (f.method !== 'CASH' && f.method !== 'GCASH') e.method = 'Choose cash or GCash.';
  if (f.method === 'GCASH' && !/^[A-Za-z0-9]{1,30}$/.test((f.gcashReference || '').replace(/\s+/g, ''))) {
    e.gcashReference = 'Enter the GCash reference number (letters or digits, up to 30).';
  }
  return e;
}

/** Expense form (FR-031, Q9: no future dates). */
export function validateExpense(f, today) {
  const e = {};
  if (!f.categoryId) e.categoryId = 'Choose a category.';
  const amount = String(f.amount ?? '').trim();
  if (!AMOUNT_RE.test(amount) || Number(amount) <= 0) e.amount = 'Enter an amount above zero, with at most 2 decimal places.';
  const description = (f.description || '').trim();
  if (!description) e.description = 'Describe the expense.';
  else if (description.length > 150) e.description = 'Description must be at most 150 characters.';
  if (!f.expenseDate) e.expenseDate = 'Choose the date.';
  else if (f.expenseDate > today) e.expenseDate = 'The expense date cannot be in the future.';
  return e;
}

export function validateEmail(email) {
  return EMAIL_RE.test(email) && email.length <= 255 ? {} : { email: 'Enter a valid email address.' };
}

/** New password and confirmation (FR-075). */
export function validateNewPassword(f) {
  const e = {};
  const passwordError = newPasswordError(f.newPassword);
  if (passwordError) e.newPassword = passwordError;
  if (!f.confirmPassword) e.confirmPassword = 'Please confirm your new password.';
  else if (f.newPassword !== f.confirmPassword) e.confirmPassword = 'Passwords do not match.';
  return e;
}

/** Change password also needs the current password, and a different new one (FR-073). */
export function validatePasswordChange(f) {
  const e = validateNewPassword(f);
  if (!f.currentPassword?.trim()) e.currentPassword = 'Current password is required.';
  else if (f.newPassword === f.currentPassword) e.newPassword = 'New password must be different from the current password.';
  return e;
}

export function validateAccount(f, { confirm = true } = {}) {
  const e = validateProfile(f);
  if (!EMAIL_RE.test(f.email || '')) e.email = 'Enter a valid email address.';
  const passwordError = newPasswordError(f.password);
  if (passwordError) e.password = passwordError;
  if (confirm && f.password !== f.confirmPassword) e.confirmPassword = 'Passwords do not match.';
  return e;
}
