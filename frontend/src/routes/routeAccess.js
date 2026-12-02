// Which roles may open which pages (SRS Appendix F). App.jsx guards the routes with these lists, and sign-in
// uses canOpen() so it only returns a user to a page his or her role may open.
export const ROLES = {
  ANY: ['GUEST', 'STAFF', 'OWNER'],
  GUEST: ['GUEST'],
  STAFF: ['STAFF', 'OWNER'],
  OWNER: ['OWNER'],
};

const RULES = [
  ['/owner', ROLES.OWNER],
  ['/staff', ROLES.STAFF],
  ['/guest', ROLES.GUEST],
  ['/book', ROLES.GUEST],
  ['/profile', ROLES.ANY],
  ['/rooms', ROLES.ANY],
];

/** True when a signed-in user with this role may open the path (query string ignored). Unknown paths: false. */
export function canOpen(path, role) {
  if (typeof path !== 'string' || !path.startsWith('/') || path.startsWith('//')) return false;
  const pathname = path.split(/[?#]/)[0];
  const rule = RULES.find(([prefix]) => pathname === prefix || pathname.startsWith(`${prefix}/`));
  return !!rule && rule[1].includes(role);
}
