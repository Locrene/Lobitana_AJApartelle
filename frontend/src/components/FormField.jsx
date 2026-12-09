import { useId, useState } from 'react';
import Icon from './Icon';

export default function FormField({ label, name, type = 'text', value, onChange, error, hint, ...rest }) {
  const id = useId();
  const note = error || hint;
  const isPassword = type === 'password';
  const [shown, setShown] = useState(false);
  const input = (
    <input id={id} name={name} type={isPassword && shown ? 'text' : type} value={value} onChange={onChange} aria-invalid={!!error}
      aria-describedby={note ? `${id}-note` : undefined} {...rest} />
  );
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      {isPassword ? (
        // Password fields get a show/hide button inside the box.
        <div className="pw-wrap">
          {input}
          <button type="button" className="pw-toggle" aria-controls={id} aria-pressed={shown}
            aria-label={shown ? 'Hide password' : 'Show password'} title={shown ? 'Hide password' : 'Show password'}
            onClick={() => setShown((s) => !s)}>
            <Icon name={shown ? 'eyeOff' : 'eye'} />
          </button>
        </div>
      ) : input}
      {note && <small id={`${id}-note`} className={error ? 'error' : 'hint'}>{note}</small>}
    </div>
  );
}
