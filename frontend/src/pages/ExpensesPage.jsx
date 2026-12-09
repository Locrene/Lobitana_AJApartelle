import { useCallback, useEffect, useState } from 'react';
import FormField from '../components/FormField';
import { expenseService, newRequestId } from '../services/bookingService';
import { formatDate, formatDateTime, peso, todayInManila } from '../services/format';
import { validateExpense } from '../services/validation';
import InlineStatus from '../components/InlineStatus';

/**
 * Daily expenses (FR-031, FR-032): open this page, fill in one form, Save (two actions); today's list and total
 * are below. The date defaults to today and cannot be in the future (Q9).
 */
export default function ExpensesPage() {
  const today = todayInManila();
  const empty = { categoryId: '', amount: '', description: '', expenseDate: today };
  const [categories, setCategories] = useState([]);
  const [form, setForm] = useState(empty);
  const [requestId, setRequestId] = useState(newRequestId);
  const [list, setList] = useState(null);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);

  const loadList = useCallback(() => expenseService.list(today).then(setList).catch((e) => setMessage(e.message)), [today]);
  useEffect(() => {
    expenseService.categories().then(setCategories).catch((e) => setMessage(e.message));
    loadList();
  }, [loadList]);

  const onChange = (e) => setForm({ ...form, [e.target.name]: e.target.value });

  const onSubmit = async (e) => {
    e.preventDefault();
    setMessage(''); setNotice('');
    const errs = validateExpense(form, today);
    setErrors(errs);
    if (Object.keys(errs).length) return;
    setBusy(true);
    try {
      const saved = await expenseService.record({
        categoryId: Number(form.categoryId), amount: form.amount.trim(), description: form.description.trim(),
        expenseDate: form.expenseDate, clientRequestId: requestId,
      });
      setNotice(`${peso(saved.amount)} saved${saved.expenseDate === today ? '' : ` for ${formatDate(saved.expenseDate)}`}`);
      setForm({ ...empty, categoryId: form.categoryId });
      setRequestId(newRequestId());
      await loadList();
    } catch (err) {
      setErrors(err.fieldErrors || {});
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Expenses</h1>
          <p className="meta">Record what you paid for today, such as supplies or repairs.</p>
        </div>
      </div>
      {message && <p className="alert">{message}</p>}
      {/* Form above the list in one column, fields two across, so neither card leaves a large empty area. */}
      <div className="expense-layout">
        <form className="card form-stack" onSubmit={onSubmit} noValidate aria-labelledby="new-expense">
          <h2 className="card-title" id="new-expense">New expense</h2>
          <div className="field">
            <label htmlFor="expense-category">Category</label>
            <select id="expense-category" name="categoryId" value={form.categoryId} onChange={onChange} aria-invalid={!!errors.categoryId}>
              <option value="">Choose a category</option>
              {categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
            {errors.categoryId && <small className="error">{errors.categoryId}</small>}
          </div>
          <FormField label="Amount (PHP)" name="amount" inputMode="decimal" value={form.amount} onChange={onChange} error={errors.amount} />
          <FormField label="What was it for?" name="description" value={form.description} onChange={onChange} error={errors.description}
            maxLength={150} hint="For example: detergent and trash bags" />
          <FormField label="Date" name="expenseDate" type="date" max={today} value={form.expenseDate} onChange={onChange} error={errors.expenseDate} />
          <div className="submit-row">
            <button type="submit" disabled={busy}>{busy ? 'Saving...' : 'Save expense'}</button>
            <InlineStatus>{notice}</InlineStatus>
          </div>
        </form>
        <section className="card" aria-labelledby="today-expenses">
          <h2 className="card-title" id="today-expenses">Today&apos;s expenses{list && <span className="count">{list.count}</span>}</h2>
          {!list ? <p className="loading">Loading...</p> : (
            <>
              <div className="total-line"><span>Total today</span><strong>{peso(list.total)}</strong></div>
              {list.count === 0 ? <p className="empty">No expenses recorded today.</p> : (
                <div className="table-wrap"><table>
                  <thead><tr><th>Category</th><th>Description</th><th className="num">Amount</th><th>Recorded by</th></tr></thead>
                  <tbody>
                    {list.items.map((x) => (
                      <tr key={x.id}>
                        <td><span className="main">{x.category}</span></td>
                        <td data-label="Description">{x.description}</td>
                        <td className="num" data-label="Amount">{peso(x.amount)}</td>
                        <td data-label="Recorded by">{x.recordedByName}<br /><small>{formatDateTime(x.recordedAt)}</small></td>
                      </tr>
                    ))}
                  </tbody>
                </table></div>
              )}
            </>
          )}
        </section>
      </div>
    </>
  );
}
