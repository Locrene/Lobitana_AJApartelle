import { NavLink } from 'react-router-dom';

const TABS = [
  { to: '/owner/rooms', label: 'Rooms', intro: 'Add your rooms and choose what type each one is.' },
  { to: '/owner/room-types', label: 'Types & rates', intro: 'Set the guest capacity, description and nightly rate of each kind of room.' },
];

/**
 * Owner "Rooms & Rates" (FR-059, FR-060): one heading with two tabs. Each tab is the existing page at its own URL
 * (/owner/rooms and /owner/room-types), so old links open the matching tab and route access is unchanged.
 */
export default function RoomsRatesTabs({ current }) {
  const tab = TABS.find((t) => t.to === current);
  return (
    <div className="page-head display tabbed-head">
      <div>
        <h1>Rooms &amp; Rates</h1>
        <p className="meta">{tab?.intro}</p>
      </div>
      <nav className="tabs" aria-label="Rooms and rates">
        {TABS.map((t) => <NavLink key={t.to} to={t.to} end>{t.label}</NavLink>)}
      </nav>
    </div>
  );
}
