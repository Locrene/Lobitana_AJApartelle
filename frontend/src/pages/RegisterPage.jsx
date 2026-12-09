import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import FormField from '../components/FormField';
import AuthBrand from '../components/AuthBrand';
import BackHome from '../components/BackHome';
import { authService } from '../services/authService';
import { validateAccount } from '../services/validation';

const EMPTY = { firstName: '', lastName: '', email: '', mobileNumber: '', password: '', confirmPassword: '' };
// The backend keeps one full name of 2 to 100 characters (RegisterRequest, users.full_name VARCHAR(100), FR-071).
// First name up to 49 and last name up to 50, plus the space between them, always fit.
const FIRST_MAX = 49;
const LAST_MAX = 50;

/** First and last name checks, then the shared account checks on the joined full name. */
function validateRegister(form) {
  const first = form.firstName.trim();
  const last = form.lastName.trim();
  const e = {};
  if (!first) e.firstName = 'First name is required.';
  else if (first.length > FIRST_MAX) e.firstName = `First name must be at most ${FIRST_MAX} characters.`;
  if (!last) e.lastName = 'Last name is required.';
  else if (last.length > LAST_MAX) e.lastName = `Last name must be at most ${LAST_MAX} characters.`;
  const shared = validateAccount({ ...form, fullName: `${first} ${last}`.trim() });
  const { fullName: nameError, ...rest } = shared;
  if (nameError && !e.firstName && !e.lastName) e.firstName = nameError;
  return { ...e, ...rest };
}

/** A full-name error from the server is shown under First name. */
function fieldErrorsFromServer(fieldErrors = {}) {
  const { fullName, ...rest } = fieldErrors;
  return fullName ? { ...rest, firstName: fullName } : rest;
}

export default function RegisterPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage('');
    const errs = validateRegister(form);
    setErrors(errs);
    if (Object.keys(errs).length) return;

    setBusy(true);
    try {
      const { firstName, lastName, ...account } = form;
      await authService.register({ ...account, fullName: `${firstName.trim()} ${lastName.trim()}` });
      // Keep the page that asked for sign-in (e.g. a booking step), so sign-in returns there.
      navigate('/login', { replace: true, state: { registered: true, from: location.state?.from } });
    } catch (err) {
      setErrors(fieldErrorsFromServer(err.fieldErrors || {}));
      setMessage(err.message);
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
          <h2 className="auth-title">Create a guest account</h2>
          <p className="auth-intro">Create an account to request bookings.</p>
        </div>
        {message && <p className="alert">{message}</p>}
        <div className="name-pair">
          <FormField label="First name" name="firstName" value={form.firstName} onChange={onChange} error={errors.firstName}
            autoComplete="given-name" maxLength={FIRST_MAX} />
          <FormField label="Last name" name="lastName" value={form.lastName} onChange={onChange} error={errors.lastName}
            autoComplete="family-name" maxLength={LAST_MAX} />
        </div>
        <FormField label="Email" name="email" type="email" value={form.email} onChange={onChange} error={errors.email} autoComplete="email" />
        <FormField label="Mobile number" name="mobileNumber" value={form.mobileNumber} onChange={onChange} error={errors.mobileNumber} hint="11 digits, starting with 09." inputMode="numeric" maxLength={11} />
        <FormField label="Password" name="password" type="password" value={form.password} onChange={onChange} error={errors.password} autoComplete="new-password" />
        <FormField label="Confirm password" name="confirmPassword" type="password" value={form.confirmPassword} onChange={onChange} error={errors.confirmPassword} autoComplete="new-password" />
        <button type="submit" disabled={busy}>{busy ? 'Creating account...' : 'Create account'}</button>
        <p className="auth-alt">Already have an account? <Link className="text-link" to="/login" state={location.state}>Sign in</Link></p>
      </form>
    </main>
  );
}
