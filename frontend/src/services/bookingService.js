import { api } from './api';

const query = (params) => new URLSearchParams(params).toString();

// Public room list and availability (FR-001, FR-002, FR-003, FR-005). No sign-in needed.
export const roomService = {
  list: () => api.get('/rooms'),
  availability: (checkIn, checkOut) => api.get(`/rooms/availability?${query({ checkIn, checkOut })}`),
};

// The signed-in guest's own bookings (FR-006 to FR-012).
export const bookingService = {
  create: (data) => api.post('/bookings', data), // { roomId, checkIn, checkOut, guestName, guestMobile }
  // One page of the guest's own bookings: { items, page, size, totalItems, totalPages }. tab = upcoming, past or
  // cancelled (the tab counts come from GET /guest/dashboard, bookings.tabs).
  mine: ({ tab, page = 0, size } = {}) => {
    const p = new URLSearchParams({ page });
    if (tab) p.set('tab', tab);
    if (size) p.set('size', size);
    return api.get(`/bookings/mine?${p}`);
  },
  cancel: (id, reason) => api.post(`/bookings/${id}/cancel`, reason ? { reason } : {}),
};

// Owner: Google Calendar updates by status, newest first (FR-051): { items, page, size, totalItems, totalPages }.
export const calendarSyncService = {
  list: ({ status = 'FAILED', page = 0 } = {}) => api.get(`/owner/outbox?${query({ status, page })}`),
};

// Front-desk workflow for staff and the owner (FR-014 to FR-025).
export const staffService = {
  today: () => api.get('/staff/today'), // FR-014, FR-021
  // One page of bookings: { items, page, size, totalItems, totalPages }, upcoming first (default size 20).
  bookings: ({ status, from, to, page = 0, size } = {}) => {
    const p = new URLSearchParams({ page });
    (status || []).forEach((s) => p.append('status', s));
    if (from) p.set('from', from);
    if (to) p.set('to', to);
    if (size) p.set('size', size);
    return api.get(`/staff/bookings?${p}`);
  },
  booking: (id) => api.get(`/bookings/${id}`),
  confirm: (id) => api.post(`/bookings/${id}/confirm`), // FR-015
  decline: (id, reason) => api.post(`/bookings/${id}/decline`, reason ? { reason } : {}), // FR-016
  walkIn: (data) => api.post('/bookings/walk-in', data), // FR-017: { source, roomId, checkIn, checkOut, guestName, guestMobile }
  cancel: (id, reason) => api.post(`/bookings/${id}/cancel`, { reason }), // FR-019, reason required
  checkIn: (id) => api.post(`/bookings/${id}/check-in`), // FR-022
  // FR-023/FR-024: without confirmUnpaid, a balance gives 409 UNPAID_BALANCE with err.details.balance.
  checkOut: (id, confirmUnpaid = false) => api.post(`/bookings/${id}/check-out`, { confirmUnpaid }),
  // FR-018: new room and/or dates of a CONFIRMED booking; the server recalculates the total.
  change: (id, { roomId, checkIn, checkOut }) => api.patch(`/bookings/${id}`, { roomId, checkIn, checkOut }),
  rooms: () => api.get('/staff/rooms'),
  roomBoard: () => api.get('/staff/rooms/board'), // FR-026: { date, counts, rooms }
  setRoomStatus: (id, status) => api.patch(`/rooms/${id}/status`, { status }), // FR-025
};

/**
 * A new id for one filled-in form. Sent with a payment or expense, it lets the server save a form that was
 * submitted twice (double tap, retry) only once.
 */
export function newRequestId() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
  const b = globalThis.crypto.getRandomValues(new Uint8Array(16)); // randomUUID needs HTTPS or localhost
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  const h = [...b].map((x) => x.toString(16).padStart(2, '0')).join('');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

// Payments received at the front desk (FR-027, FR-028). The reply holds the payment and the updated booking.
export const paymentService = {
  list: (bookingId) => api.get(`/bookings/${bookingId}/payments`),
  // data: { amount, method: 'CASH' | 'GCASH', gcashReference?, clientRequestId }
  record: (bookingId, data) => api.post(`/bookings/${bookingId}/payments`, data),
  // FR-029, owner only: reason required; the payment stays listed but leaves every total.
  voidPayment: (paymentId, reason) => api.post(`/owner/payments/${paymentId}/void`, { reason }),
};

// Owner activity log (FR-038): { from?, to?, userId?, page, size } → { items, page, totalPages, totalItems }.
export const auditService = {
  search: ({ from, to, userId, page = 0, size = 50 } = {}) => {
    const p = new URLSearchParams({ page: String(page), size: String(size) });
    if (from) p.set('from', from);
    if (to) p.set('to', to);
    if (userId) p.set('userId', String(userId));
    return api.get(`/owner/audit?${p}`);
  },
};

// Daily expenses (FR-031, FR-032).
export const expenseService = {
  categories: () => api.get('/expense-categories'),
  list: (date) => api.get(`/expenses${date ? `?${query({ date })}` : ''}`), // { date, count, total, items }
  // data: { categoryId, amount, description, expenseDate?, clientRequestId }
  record: (data) => api.post('/expenses', data),
};

// Owner reports (FR-036): month as YYYY-MM.
export const reportService = {
  monthly: (month) => api.get(`/owner/reports/monthly?${query({ month })}`),
};

// Owner management of room types, rates and rooms (FR-059, FR-060).
export const ownerRoomService = {
  listTypes: () => api.get('/owner/room-types'),
  createType: (data) => api.post('/owner/room-types', data),
  updateType: (id, data) => api.put(`/owner/room-types/${id}`, data),
  listRooms: () => api.get('/owner/rooms'),
  createRoom: (data) => api.post('/owner/rooms', data),
  updateRoom: (id, data) => api.put(`/owner/rooms/${id}`, data), // { roomNumber, roomTypeId, active }
};
