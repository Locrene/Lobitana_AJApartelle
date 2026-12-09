import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import Icon from './Icon';
import Logo from './Logo';

// Navigation per role (SRS Appendix F). Only links to pages that exist and are allowed for the role.
// My Profile is reached from the name block at the bottom of the menu; Walk-in from the Today and Bookings pages.
// Visitors and guests: Home is the public page at "/" (rooms and availability). My Profile opens from the name.
const HOME = { to: '/', label: 'Home', icon: 'desk' };
// Guided daily workflow (Features 3 and 4): Today first, then the other front-desk tasks.
const FRONT_DESK = {
  label: 'Front desk',
  items: [
    { to: '/staff', label: 'Today', icon: 'desk' },
    { to: '/staff/bookings', label: 'Bookings', icon: 'calendar' },
    { to: '/staff/rooms', label: 'Room Status', icon: 'key' },
  ],
};
const MONEY = { label: 'Money', items: [{ to: '/staff/expenses', label: 'Expenses', icon: 'wallet' }] };
const NAV = {
  GUEST: [{
    items: [
      HOME,
      { to: '/guest', label: 'My Bookings', icon: 'calendar' },
    ],
  }],
  STAFF: [FRONT_DESK, MONEY],
  OWNER: [
    {
      label: 'Overview',
      items: [
        { to: '/owner', label: 'Dashboard', icon: 'dashboard' },
        { to: '/owner/reports', label: 'Monthly Report', icon: 'chart' },
        { to: '/owner/activity', label: 'Activity Log', icon: 'activity' },
      ],
    },
    FRONT_DESK,
    MONEY,
    {
      label: 'Setup',
      items: [
        // One link for both tabs of Rooms & Rates.
        { to: '/owner/rooms', also: ['/owner/room-types'], label: 'Rooms & Rates', icon: 'bed' },
        { to: '/owner/staff', label: 'Staff Accounts', icon: 'users' },
      ],
    },
  ],
};

const ROLE_LABEL = { GUEST: 'Guest', STAFF: 'Front desk', OWNER: 'Owner' };

const initials = (name = '') => name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0].toUpperCase()).join('');

// Below the sidebar breakpoint (the sidebar starts at 901px) the staff/owner menu groups collapse (ISS-09).
const NARROW_MENU = '(max-width: 900px)';
function useNarrowMenu() {
  const [narrow, setNarrow] = useState(() => typeof window !== 'undefined' && !!window.matchMedia?.(NARROW_MENU).matches);
  useEffect(() => {
    const query = window.matchMedia?.(NARROW_MENU);
    if (!query) return undefined;
    const onChange = () => setNarrow(query.matches);
    onChange();
    query.addEventListener('change', onChange);
    return () => query.removeEventListener('change', onChange);
  }, []);
  return narrow;
}

// The group that holds the current page: a matching link, else the area of the address (Walk-in, a booking page).
function currentGroup(groups, pathname) {
  const labelled = groups.filter((g) => g.label);
  const hit = labelled.find((g) => g.items.some((n) => pathname === n.to || n.also?.includes(pathname)
    || (n.to.split('/').length > 2 && pathname.startsWith(`${n.to}/`))));
  if (hit) return hit.label;
  if (pathname.startsWith('/staff')) return labelled.find((g) => g.items.some((n) => n.to === '/staff'))?.label;
  if (pathname.startsWith('/owner')) return labelled[0]?.label;
  return undefined;
}

export default function Layout() {
  const { user, loading, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const narrow = useNarrowMenu();
  const roleGroups = (user && NAV[user.role]) || [];
  const [openGroups, setOpenGroups] = useState(() => new Set([currentGroup(roleGroups, pathname)].filter(Boolean)));
  // Moving to another page opens that page's group; groups the person opened stay open.
  useEffect(() => {
    const label = currentGroup(roleGroups, pathname);
    if (label) setOpenGroups((prev) => (prev.has(label) ? prev : new Set(prev).add(label)));
  }, [pathname, user?.role]); // eslint-disable-line react-hooks/exhaustive-deps
  const toggleGroup = (label) => setOpenGroups((prev) => {
    const next = new Set(prev);
    if (next.has(label)) next.delete(label); else next.add(label);
    return next;
  });

  const onLogout = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  if (loading) return <p className="center">Loading...</p>;

  // Public pages (the room list) are also open to visitors who are not signed in.
  if (!user) {
    return (
      <div className="app">
        {/* Two tiers: brand and account actions on top, page links below in a quieter row. */}
        <header className="topbar tiered">
          <div className="tier-1">
            <Link to="/" className="brand" aria-label="AJ Apartelle home"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></Link>
            <div className="who">
              <Link className="button-link ghost-on-dark" to="/login">Sign in</Link>
              <Link className="button-link on-dark" to="/register">Create account</Link>
            </div>
          </div>
        </header>
        {/* key: each page change replays the short page-in animation (CSS, off under reduced motion). */}
        <main className="content" key={pathname}><Outlet /></main>
      </div>
    );
  }

  const link = (n) => {
    if (!n.also) return <NavLink key={n.to} to={n.to} end><Icon name={n.icon} />{n.label}</NavLink>;
    // A link that stands for more than one page (the two Rooms & Rates tabs).
    const active = pathname === n.to || n.also.includes(pathname);
    return (
      <Link key={n.to} to={n.to} className={active ? 'active' : undefined} aria-current={active ? 'page' : undefined}>
        <Icon name={n.icon} />{n.label}
      </Link>
    );
  };
  const groups = NAV[user.role] || [];
  const profile = (
    <NavLink to="/profile" end className="who-link" aria-label="Open my profile">
      <span className="avatar" aria-hidden="true">{initials(user.fullName)}</span>
      <span className="who-text">
        <span className="name">{user.fullName}</span>
        <span className="who-hint">{ROLE_LABEL[user.role] || user.role} · View profile</span>
      </span>
      <Icon name="chevron" />
    </NavLink>
  );
  const logoutButton = <button onClick={onLogout}><Icon name="logout" />Log out</button>;

  if (user.role === 'GUEST') {
    return (
      <div className="app">
        <header className="topbar tiered">
          <div className="tier-1">
            <Link to="/" className="brand" aria-label="AJ Apartelle home"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></Link>
            <div className="who">{profile}{logoutButton}</div>
          </div>
          <nav aria-label="Main" className="tier-2">{groups.flatMap((g) => g.items).map(link)}</nav>
        </header>
        <main className="content" key={pathname}><Outlet /></main>
      </div>
    );
  }

  return (
    // Staff and the owner have many pages: a sidebar on wide screens.
    <div className="app with-side">
      <header className="topbar">
        <div className="brand"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></div>
        <nav aria-label="Main" className={groups.some((g) => g.label) ? 'grouped' : undefined}>
          {groups.map((g) => {
            if (!g.label) return g.items.map(link);
            const id = `nav-${g.label.toLowerCase().replace(/\s+/g, '-')}`;
            const open = !narrow || openGroups.has(g.label);
            return (
              <div key={g.label} className={narrow ? 'nav-group collapsible' : 'nav-group'} role="group" aria-labelledby={`${id}-label`}>
                {narrow ? (
                  // Phones and tablets (ISS-09): the label is a button that shows or hides the group's links.
                  <button type="button" className="nav-label nav-toggle" id={`${id}-label`} aria-expanded={open}
                    aria-controls={`${id}-links`} onClick={() => toggleGroup(g.label)}>
                    <span>{g.label}</span><Icon name="chevron" />
                  </button>
                ) : <p className="nav-label" id={`${id}-label`}>{g.label}</p>}
                <div className="nav-links" id={`${id}-links`} hidden={!open}>{g.items.map(link)}</div>
              </div>
            );
          })}
        </nav>
        <div className="who">{profile}{logoutButton}</div>
      </header>
      <main className="content" key={pathname}><Outlet /></main>
    </div>
  );
}
