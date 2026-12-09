import { useEffect, useState } from 'react';
import { reportService } from '../services/bookingService';
import { formatDate, formatDateTime, peso, STATUS_LABEL, todayInManila } from '../services/format';

const SOURCE_LABEL = { ONLINE: 'Online requests', WALK_IN: 'Walk-ins', PHONE: 'Phone bookings' };
const METHOD_LABEL = { CASH: 'Cash', GCASH: 'GCash' };

/**
 * Owner monthly summary (FR-036): bookings by status and source (check-in date in the month), nights sold
 * (nights inside the month of confirmed, checked-in and checked-out stays), occupancy rate, income by payment
 * method, expenses by category and net income. Choosing a month loads it straight away.
 */
export default function MonthlyReportPage() {
  const [month, setMonth] = useState(todayInManila().slice(0, 7));
  const [report, setReport] = useState(null);
  const [message, setMessage] = useState('');

  useEffect(() => {
    if (!/^\d{4}-\d{2}$/.test(month)) return undefined;
    let stale = false;
    setMessage('');
    reportService.monthly(month)
      .then((r) => { if (!stale) setReport(r); })
      .catch((e) => { if (!stale) { setReport(null); setMessage(e.message); } });
    return () => { stale = true; };
  }, [month]);

  return (
    <>
      <div className="page-head display">
        <div>
          <h1>Monthly Report</h1>
          <p className="meta">Bookings, occupancy, income and expenses for one month.</p>
        </div>
        <div className="field month-field">
          <label htmlFor="report-month">Show month</label>
          <input id="report-month" type="month" value={month} onChange={(e) => setMonth(e.target.value)} />
        </div>
      </div>
      {message && <p className="alert">{message}</p>}
      {report && (
        <>
          <section className="stats report-figures" aria-label="Summary">
            <div className="stat net"><strong>{peso(report.netIncome)}</strong><span>Net income</span></div>
            <div className="stat"><strong>{peso(report.totalIncome)}</strong><span>Income</span></div>
            <div className="stat"><strong>{peso(report.totalExpenses)}</strong><span>Expenses</span></div>
            <div className="stat"><strong>{report.occupancyRate}%</strong><span>Occupancy</span></div>
            <div className="stat"><strong>{report.nightsSold}</strong><span>Nights sold</span></div>
          </section>
          <p className="meta stat-note">
            {formatDate(report.firstDay)} to {formatDate(report.lastDay)}. Occupancy = {report.nightsSold} nights sold ÷
            ({report.activeRooms} active rooms × {report.daysInMonth} days). Made {formatDateTime(report.generatedAt)}.
          </p>
          <div className="cols-2">
            <section className="card" aria-labelledby="report-bookings">
              <h2 className="card-title" id="report-bookings">Bookings checking in this month<span className="count">{report.bookingsTotal}</span></h2>
              <div className="report-tables">
                <div className="table-wrap keep"><table>
                  <thead><tr><th>Status</th><th className="num">Bookings</th></tr></thead>
                  <tbody>
                    {Object.entries(report.bookingsByStatus).map(([s, n]) => (
                      <tr key={s}><td><span className="chip" data-status={s}>{STATUS_LABEL[s] || s}</span></td><td className="num">{n}</td></tr>
                    ))}
                  </tbody>
                </table></div>
                <div className="table-wrap keep"><table>
                  <thead><tr><th>Booked by</th><th className="num">Bookings</th></tr></thead>
                  <tbody>
                    {Object.entries(report.bookingsBySource).map(([s, n]) => <tr key={s}><td>{SOURCE_LABEL[s] || s}</td><td className="num">{n}</td></tr>)}
                  </tbody>
                </table></div>
              </div>
            </section>
            <section className="card" aria-labelledby="report-money">
              <h2 className="card-title" id="report-money">Income and expenses</h2>
              <div className="report-tables">
                <div className="table-wrap keep"><table>
                  <caption className="table-caption">Income by payment method</caption>
                  <thead><tr><th>Method</th><th className="num">Amount</th></tr></thead>
                  <tbody>
                    {Object.entries(report.incomeByMethod).map(([m, v]) => <tr key={m}><td>{METHOD_LABEL[m] || m}</td><td className="num">{peso(v)}</td></tr>)}
                    <tr className="total-row"><td>Total</td><td className="num">{peso(report.totalIncome)}</td></tr>
                  </tbody>
                </table></div>
                <div className="table-wrap keep">
                  {report.expensesByCategory.length === 0 ? (
                    <><p className="table-caption">Expenses by category</p><p className="empty">No expenses this month.</p></>
                  ) : (
                    <table>
                      <caption className="table-caption">Expenses by category</caption>
                      <thead><tr><th>Category</th><th className="num">Amount</th></tr></thead>
                      <tbody>
                        {report.expensesByCategory.map((c) => <tr key={c.categoryId}><td>{c.category}</td><td className="num">{peso(c.total)}</td></tr>)}
                        <tr className="total-row"><td>Total</td><td className="num">{peso(report.totalExpenses)}</td></tr>
                      </tbody>
                    </table>
                  )}
                </div>
              </div>
            </section>
          </div>
        </>
      )}
    </>
  );
}
