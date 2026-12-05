// Single place for HTTP calls. The JWT lives in an httpOnly cookie, so we only send credentials.
const BASE = '/api/v1';

export class ApiError extends Error {
  constructor(status, body) {
    super(body?.message || `Request failed (${status})`);
    this.status = status;
    this.code = body?.code;
    this.fieldErrors = body?.fieldErrors || {};
    this.details = body?.details || {}; // e.g. { balance } with UNPAID_BALANCE (FR-024)
  }
}

// One global answer to an ended session (hardening, audit 2.2): an expired, revoked or invalid token gets 401 from
// any signed-in call, and AuthContext then signs the user out and opens /login. The /auth/* calls are left out:
// a wrong password (login) and "not signed in" (me) are normal answers there, so they never start a redirect loop.
let onSessionEnded = null;

export function setSessionEndedHandler(handler) {
  onSessionEnded = handler;
}

async function request(method, path, body) {
  const res = await fetch(BASE + path, {
    method,
    credentials: 'include',
    headers: body ? { 'Content-Type': 'application/json' } : undefined,
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    const err = new ApiError(res.status, data);
    if (res.status === 401 && !path.startsWith('/auth/') && onSessionEnded) {
      err.sessionEnded = true; // pages can skip their own error message; the redirect is already on its way
      onSessionEnded();
    }
    throw err;
  }
  return data;
}

export const api = {
  get: (p) => request('GET', p),
  post: (p, b) => request('POST', p, b),
  put: (p, b) => request('PUT', p, b),
  patch: (p, b) => request('PATCH', p, b),
};
