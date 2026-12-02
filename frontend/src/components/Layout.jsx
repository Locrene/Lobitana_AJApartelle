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
        { to: '/owner/activity', label: 'Activity Log', icon: 'users' },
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

export default function Layout() {
  const { user, loading, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();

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
            <div className="brand"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></div>
            <div className="who">
              <Link className="who-login" to="/login">Log in</Link>
              <Link className="button-link on-dark" to="/register">Register</Link>
            </div>
          </div>
          <nav aria-label="Main" className="tier-2">
            <NavLink to={HOME.to} end><Icon name={HOME.icon} />{HOME.label}</NavLink>
          </nav>
        </header>
        <main className="content"><Outlet /></main>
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
            <div className="brand"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></div>
            <div className="who">{profile}{logoutButton}</div>
          </div>
          <nav aria-label="Main" className="tier-2">{groups.flatMap((g) => g.items).map(link)}</nav>
        </header>
        <main className="content"><Outlet /></main>
      </div>
    );
  }

  return (
    // Staff and the owner have many pages: a sidebar on wide screens.
    <div className="app with-side">
      <header className="topbar">
        <div className="brand"><Logo size={36} /><span className="wordmark">AJ Apartelle</span></div>
        <nav aria-label="Main" className={groups.some((g) => g.label) ? 'grouped' : undefined}>
          {groups.map((g) => (g.label ? (
            <div key={g.label} className="nav-group" role="group" aria-labelledby={`nav-${g.label}`}>
              <p className="nav-label" id={`nav-${g.label}`}>{g.label}</p>
              {g.items.map(link)}
            </div>
          ) : g.items.map(link)))}
        </nav>
        <div className="who">{profile}{logoutButton}</div>
      </header>
      <main className="content"><Outlet /></main>
    </div>
  );
}
