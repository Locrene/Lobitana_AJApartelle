import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import FormField from '../components/FormField';
import AuthBrand from '../components/AuthBrand';
import BackHome from '../components/BackHome';
import { DASHBOARD_BY_ROLE, useAuth } from '../context/AuthContext';
import { canOpen } from '../routes/routeAccess';
import { EMAIL_RE } from '../services/validation';

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ email: '', password: '' });
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage('');
    const errs = {};
    if (!EMAIL_RE.test(form.email)) errs.email = 'Enter a valid email address.';
    if (!form.password) errs.password = 'Password is required.';
    setErrors(errs);
    if (Object.keys(errs).length) return;

    setBusy(true);
    try {
      const user = await login(form.email, form.password);
      // Back to the page that asked for sign-in (e.g. a booking step) only if this role may open it.
      // Otherwise a guest goes to the public home (rooms and availability), staff and the owner to their dashboard.
      const from = location.state?.from;
      const fallback = user.role === 'GUEST' ? '/' : DASHBOARD_BY_ROLE[user.role];
      navigate(canOpen(from, user.role) ? from : fallback, { replace: true });
    } catch (err) {
      setMessage(err.message || 'Login failed.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <main className="auth-page">
      <BackHome />
      <AuthBrand />
      <form className="card auth-card" onSubmit={onSubmit} noValidate>
        <div>
          <h2 className="auth-title">Sign in</h2>
          <p className="auth-intro">Good to see you again.</p>
        </div>
        {location.state?.registered && <p className="success" role="status">Account created. You can now sign in.</p>}
        {location.state?.sessionEnded && !message && <p className="alert" role="status">Your session ended. Please sign in again.</p>}
        {message && <p className="alert">{message}</p>}
        <FormField label="Email" name="email" type="email" value={form.email} onChange={onChange} error={errors.email} autoComplete="email" />
        <FormField label="Password" name="password" type="password" value={form.password} onChange={onChange} error={errors.password} autoComplete="current-password" />
        <button type="submit" disabled={busy}>{busy ? 'Signing in...' : 'Sign in'}</button>
        <Link className="text-link" to="/forgot-password">Forgot password?</Link>
        <p className="auth-alt">No account yet? <Link className="text-link" to="/register" state={location.state}>Create a guest account</Link></p>
      </form>
    </main>
  );
}
