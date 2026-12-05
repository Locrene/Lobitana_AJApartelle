import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';

/** Loads a dashboard endpoint. A 401 (ended session) is handled once for the whole app in services/api.js. */
export default function useDashboard(loader) {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const load = () => loader()
    .then(setData)
    .catch((err) => {
      if (err.sessionEnded) return;
      if (err.status === 403) navigate('/unauthorized', { replace: true });
      else setError(err.message);
    });

  useEffect(() => { load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  // reload: the guest's My Bookings page refreshes its summary after a cancellation.
  return { data, error, reload: load };
}
