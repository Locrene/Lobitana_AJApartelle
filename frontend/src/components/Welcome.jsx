const TZ = 'Asia/Manila';

function greeting(now) {
  const hour = Number(new Intl.DateTimeFormat('en-US', { timeZone: TZ, hour: 'numeric', hourCycle: 'h23' }).format(now));
  if (hour < 12) return 'Good morning';
  if (hour < 18) return 'Good afternoon';
  return 'Good evening';
}

/** Dashboard greeting: one line with the person's first name and today's date in Manila. */
export default function Welcome({ fullName }) {
  const now = new Date();
  const date = new Intl.DateTimeFormat('en-PH', { timeZone: TZ, weekday: 'long', month: 'long', day: 'numeric', year: 'numeric' }).format(now);
  const first = (fullName || '').trim().split(/\s+/)[0];

  return (
    <div className="page-head greet">
      <div>
        <h1>{greeting(now)}{first ? `, ${first}` : ''}</h1>
        <p className="meta">{date}</p>
      </div>
    </div>
  );
}
