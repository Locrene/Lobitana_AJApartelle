import { Link } from 'react-router-dom';
import AuthBrand from '../components/AuthBrand';
import { DASHBOARD_BY_ROLE, useAuth } from '../context/AuthContext';

/**
 * Unknown addresses (hardening, audit 2.1): a plain "page not found" message instead of a silent redirect, with one
 * way back: Home for visitors, the user's own dashboard when signed in. Same layout as the 403 page.
 */
export default function NotFoundPage() {
  const { user, loading } = useAuth();
  if (loading) return <p className="center">Loading...</p>;
  return (
    <main className="auth-page">
      <AuthBrand />
      <div className="card auth-card">
        <div>
          <h2 className="auth-title">Page not found (404)</h2>
          <p className="auth-intro">We can&apos;t find this page. Check the address, or go back to where you started.</p>
        </div>
        {user
          ? <Link className="button-link" to={DASHBOARD_BY_ROLE[user.role]}>Go to my dashboard</Link>
          : <Link className="button-link" to="/">Go to Home</Link>}
      </div>
    </main>
  );
}
