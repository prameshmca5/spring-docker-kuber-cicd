import React, { useContext, useState } from 'react';
import { Zap, Smartphone, Wifi, Droplets, Flame, Shield, CalendarClock } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { billers } from '../data/demoData';
import { errorMessage, formatCurrency, formatDate, maskNumber, titleCase } from '../utils/format';

const ICONS = { Zap, Smartphone, Wifi, Droplets, Flame, Shield };
const PILL = { SCHEDULED: 'warn', PAID: '', FAILED: 'warn', CANCELLED: 'muted' };
const today = () => new Date().toLocaleDateString('en-CA');   // YYYY-MM-DD in local time

// Payments are SCHEDULED for a due date; payment-service pays them on that
// date (debiting the account) and marks them PAID or FAILED with the reason.
const Payments = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data, reload } = useAsync(async () => {
        const [accounts, payments] = await Promise.all([BankingService.getAccounts(user?.userId), BankingService.getPayments()]);
        return { accounts, payments };
    }, String(user?.userId));
    const [biller, setBiller] = useState(billers[0].id);
    const [form, setForm] = useState({ accountId: '', amount: '', dueDate: today() });
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState(null);

    if (loading) return <Loading />;
    if (error) return <ErrorBox message={error} />;

    const { accounts, payments } = data;
    const account = accounts.find((a) => String(a.id) === String(form.accountId)) || accounts[0];
    const billerName = billers.find((b) => b.id === biller).name;
    const numberOf = (id) => accounts.find((a) => a.id === id)?.accountNumber;

    const pay = async (e) => {
        e.preventDefault();
        setBusy(true);
        setMessage(null);
        try {
            await BankingService.createPayment({ accountId: account.id, amount: Number(form.amount), billerId: biller, billerName, dueDate: form.dueDate });
            const when = form.dueDate === today() ? 'today' : `on ${formatDate(form.dueDate)}`;
            setMessage({ ok: true, text: `${billerName} payment of ${formatCurrency(form.amount)} from ${account.accountNumber} will be paid ${when}.` });
            setForm({ ...form, amount: '' });
            reload();
        } catch (err) {
            setMessage({ ok: false, text: errorMessage(err, 'The payment could not be scheduled.') });
        } finally {
            setBusy(false);
        }
    };

    const cancel = async (p) => {
        try {
            await BankingService.cancelPayment(p.id);
            setMessage({ ok: true, text: `Payment #${p.id} cancelled.` });
            reload();
        } catch (err) {
            setMessage({ ok: false, text: errorMessage(err, 'The payment could not be cancelled.') });
        }
    };

    return (
        <>
            <PageHeader title="Bill Payments" subtitle="Electricity, mobile, broadband and more, paid on the due date" />
            {message && <div className={`alert ${message.ok ? 'alert-success' : 'alert-danger'}`} role="alert">{message.text}</div>}
            <div className="row g-4">
                <div className="col-12 col-lg-6">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Choose a biller</h2></div>
                        <div className="cb-card-body">
                            <div className="cb-quick mb-4">
                                {billers.map((b) => {
                                    const Icon = ICONS[b.icon];
                                    return (
                                        <a key={b.id} href={`#${b.id}`} aria-pressed={biller === b.id}
                                            style={biller === b.id ? { background: 'var(--cb-teal-soft)', color: 'var(--cb-teal)' } : undefined}
                                            onClick={(e) => { e.preventDefault(); setBiller(b.id); }}>
                                            <Icon size={22} />{b.name}
                                        </a>
                                    );
                                })}
                            </div>
                            {accounts.length === 0 ? (
                                <div className="text-muted-cb">Open an account to pay bills.</div>
                            ) : (
                                <form onSubmit={pay} aria-label="Pay bill" className="row g-3 align-items-end">
                                    <div className="col-md-6">
                                        <label className="form-label" htmlFor="pay-from">Pay from</label>
                                        <select id="pay-from" className="form-select" value={account.id}
                                            onChange={(e) => setForm({ ...form, accountId: e.target.value })}>
                                            {accounts.map((a) => <option key={a.id} value={a.id}>{titleCase(a.accountType)} {maskNumber(a.accountNumber)}</option>)}
                                        </select>
                                    </div>
                                    <div className="col-md-6">
                                        <label className="form-label" htmlFor="pay-amount">Amount (₹)</label>
                                        <input id="pay-amount" type="number" min="1" step="0.01" required className="form-control"
                                            value={form.amount} onChange={(e) => setForm({ ...form, amount: e.target.value })} />
                                    </div>
                                    <div className="col-md-6">
                                        <label className="form-label" htmlFor="pay-due">Pay on</label>
                                        <input id="pay-due" type="date" min={today()} required className="form-control"
                                            value={form.dueDate} onChange={(e) => setForm({ ...form, dueDate: e.target.value })} />
                                    </div>
                                    <div className="col-md-6">
                                        <button type="submit" className="btn btn-accent w-100" disabled={busy}>{busy ? 'Scheduling…' : `Pay ${billerName}`}</button>
                                    </div>
                                </form>
                            )}
                            <p className="small text-muted-cb mt-3 mb-0"><CalendarClock size={14} className="me-1" />
                                Payments are made automatically on the due date; you can cancel them until then.</p>
                        </div>
                    </div>
                </div>
                <div className="col-12 col-lg-6">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Your payments</h2><span className="cb-pill muted">{payments.length}</span></div>
                        {payments.length === 0 ? <div className="cb-empty">No bill payments yet.</div> : (
                            <table className="table cb-table" aria-label="Your payments">
                                <tbody>
                                    {payments.map((p) => (
                                        <tr key={p.id}>
                                            <td>
                                                <div className="fw-semibold">{p.billerName || `Payment #${p.id}`}</div>
                                                <div className="text-muted-cb small">{maskNumber(numberOf(p.accountId))} · {p.status === 'PAID'
                                                    ? `paid ${formatDate(p.paidAt)}` : `due ${formatDate(p.dueDate)}`}</div>
                                                {p.failureReason && <div className="small text-debit">{p.failureReason}</div>}
                                            </td>
                                            <td><span className={`cb-pill ${PILL[p.status] ?? 'muted'}`}>{titleCase(p.status)}</span></td>
                                            <td className="text-end">
                                                <div className="fw-bold">{formatCurrency(p.amount)}</div>
                                                {p.status === 'SCHEDULED' && (
                                                    <button type="button" className="btn btn-link btn-sm p-0 text-danger" onClick={() => cancel(p)}
                                                        aria-label={`Cancel payment ${p.id}`}>Cancel</button>
                                                )}
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        )}
                    </div>
                </div>
            </div>
        </>
    );
};

export default Payments;
