import { useEffect, useState } from 'react';
import FormField from '../components/FormField';
import { ownerRoomService } from '../services/bookingService';
import { peso } from '../services/format';
import { validateRoomType } from '../services/validation';
import RoomsRatesTabs from './RoomsRatesTabs';
import InlineStatus from '../components/InlineStatus';

const EMPTY = { name: '', description: '', capacity: '2', nightlyRate: '' };

/** Owner-only: add and edit room types and nightly rates (FR-060). A new rate applies only to new bookings. */
export default function RoomTypesPage() {
  const [types, setTypes] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [editingId, setEditingId] = useState(null);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);

  const load = () => ownerRoomService.listTypes().then(setTypes).catch((e) => setMessage(e.message));
  useEffect(() => { load(); }, []);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const edit = (t) => {
    setEditingId(t.id);
    setForm({ name: t.name, description: t.description || '', capacity: String(t.capacity), nightlyRate: String(t.nightlyRate) });
    setErrors({}); setMessage(''); setNotice('');
  };

  const reset = () => { setEditingId(null); setForm(EMPTY); setErrors({}); };

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage(''); setNotice('');
    const errs = validateRoomType(form);
    setErrors(errs);
    if (Object.keys(errs).length) return;
    const data = { name: form.name.trim(), description: form.description.trim(), capacity: Number(form.capacity), nightlyRate: form.nightlyRate.trim() };
    setBusy(true);
    try {
      if (editingId) {
        await ownerRoomService.updateType(editingId, data);
        setNotice(`${data.name} saved. Existing bookings keep their rate.`);
      } else {
        await ownerRoomService.createType(data);
        setNotice(`${data.name} added`);
      }
      reset();
      load();
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <RoomsRatesTabs current="/owner/room-types" />
      {message && <p className="alert">{message}</p>}
      <div className="split">
        <form className="card form-stack" onSubmit={onSubmit} noValidate>
          <h2 className="card-title">{editingId ? 'Edit room type' : 'Add room type'}</h2>
          <FormField label="Name" name="name" value={form.name} onChange={onChange} error={errors.name} maxLength={50} />
          <div className="field">
            <label htmlFor="rt-description">Description (optional)</label>
            <textarea id="rt-description" name="description" value={form.description} onChange={onChange} maxLength={500}
              aria-invalid={!!errors.description} rows={3} />
            {errors.description && <small className="error">{errors.description}</small>}
          </div>
          <FormField label="Guests (capacity)" name="capacity" type="number" min={1} max={20} value={form.capacity} onChange={onChange} error={errors.capacity} />
          <FormField label="Nightly rate (PHP)" name="nightlyRate" inputMode="decimal" value={form.nightlyRate} onChange={onChange} error={errors.nightlyRate}
            hint={editingId ? 'A new rate applies only to bookings made after you save.' : undefined} />
          <div className="submit-row">
            <button type="submit" disabled={busy}>{busy ? 'Saving...' : editingId ? 'Save changes' : 'Add room type'}</button>
            {editingId && <button type="button" className="ghost" onClick={reset}>Cancel editing</button>}
            <InlineStatus>{notice}</InlineStatus>
          </div>
        </form>
        <section className="card">
          <h2 className="card-title">Room types{types && <span className="count">{types.length}</span>}</h2>
          {!types ? <p className="loading">Loading...</p> : types.length === 0 ? <p className="empty">No room types yet. Add one to start listing rooms.</p> : (
            <div className="table-wrap wide rates-list"><table>
              <thead><tr><th>Name</th><th>Guests</th><th className="num">Per night</th><th>Description</th><th><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>
                {types.map((t) => (
                  <tr key={t.id}>
                    <td><span className="main">{t.name}</span></td>
                    <td data-label="Guests">{t.capacity}</td>
                    <td className="num" data-label="Per night">{peso(t.nightlyRate)}</td>
                    <td className="wide" data-label="Description">{t.description || '—'}</td>
                    <td className="actions-cell"><div className="actions"><button type="button" className="outline" onClick={() => edit(t)}>Edit</button></div></td>
                  </tr>
                ))}
              </tbody>
            </table></div>
          )}
        </section>
      </div>
    </>
  );
}
