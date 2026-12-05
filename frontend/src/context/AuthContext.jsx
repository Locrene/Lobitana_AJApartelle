import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { setSessionEndedHandler } from '../services/api';
import { authService } from '../services/authService';

// Auth state lives only here. The user object comes from the server (/auth/me), never from local storage.
const AuthContext = createContext(null);

export const DASHBOARD_BY_ROLE = {
  GUEST: '/guest',
  STAFF: '/staff',
  OWNER: '/owner',
};

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();
  const userRef = useRef(null);
  const endingRef = useRef(false);

  useEffect(() => {
    userRef.current = user;
    if (user) endingRef.current = false; // signed in again: a later session end is handled again
  }, [user]);

  const refresh = useCallback(async () => {
    try {
      setUser(await authService.me());
    } catch {
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { refresh(); }, [refresh]);

  // A 401 from a signed-in call means the session ended (expired after 8 hours, signed out elsewhere, password
  // changed, account deactivated). Sign out here and open /login with a message; after signing in, LoginPage returns
  // to this page if the role may open it (canOpen). Several calls can fail at once, so this runs only once.
  useEffect(() => {
    setSessionEndedHandler(() => {
      if (!userRef.current || endingRef.current) return;
      endingRef.current = true;
      const from = window.location.pathname + window.location.search;
      userRef.current = null;
      setUser(null);
      navigate('/login', { replace: true, state: { from, sessionEnded: true } });
    });
    return () => setSessionEndedHandler(null);
  }, [navigate]);

  const login = async (email, password) => {
    const u = await authService.login(email, password);
    setUser(u);
    return u;
  };

  const logout = async () => {
    try { await authService.logout(); } finally { setUser(null); }
  };

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, refresh, updateUser: setUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
