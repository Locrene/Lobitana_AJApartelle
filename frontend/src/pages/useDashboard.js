import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

/** Loads a dashboard endpoint; a 401 (expired/revoked session) sends the user back to login. */
export default function useDashboard(loader) {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const { refresh } = useAuth();
  const navigate = useNavigate();

  const load = () => loader()
    .then(setData)
    .catch(async (err) => {
      if (err.status === 401) { await refresh(); navigate('/login', { replace: true }); }
      else if (err.status === 403) navigate('/unauthorized', { replace: true });
      else setError(err.message);
    });

  useEffect(() => { load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  // reload: the guest's My Bookings page refreshes its summary after a cancellation.
  return { data, error, reload: load };
}
