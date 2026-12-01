import React, { useContext, useState } from 'react';
import { Zap, Smartphone, Wifi, Droplets, Flame, Shield } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { billers } from '../data/demoData';
import { errorMessage, formatCurrency, maskNumber, titleCase } from '../utils/format';

const ICONS = { Zap, Smartphone, Wifi, Droplets, Flame, Shield };

// Bill payments are recorded by payment-service as SCHEDULED payments for
// one of your accounts (the biller list itself is demo data).
const Payments = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data, reload } = useAsync(async () => {
        const [accounts, payments] = await Promise.all([BankingService.getAccounts(user?.userId), BankingService.getPayments()]);
        const mine = new Set(accounts.map((a) => a.id));
        return { accounts, payments: payments.filter((p) => mine.has(p.accountId)).sort((a, b) => b.id - a.id) };
    }, String(user?.userId));
    const [biller, setBiller] = useState(billers[0].id);
    const [form, setForm] = useState({ accountId: '', amount: '' });
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState(null);

    if (loading) return <Loading />;
    if (error) return <ErrorBox message={error} />;

    const { accounts, payments } = data;
    const account = accounts.find((a) => String(a.id) === String(form.accountId)) || accounts[0];
    const billerName = billers.find((b) => b.id === biller).name;

    const pay = async (e) => {
        e.preventDefault();
        setBusy(true);
        setMessage(null);
        try {
            await BankingService.createPayment({ accountId: account.id, amount: Number(form.amount), status: 'SCHEDULED' });
            setMessage({ ok: true, text: `${billerName} payment of ${formatCurrency(form.amount)} scheduled from ${account.accountNumber}.` });
            setForm({ accountId: form.accountId, amount: '' });
            reload();
        } catch (err) {
            setMessage({ ok: false, text: errorMessage(err, 'The payment could not be scheduled.') });
        } finally {
            setBusy(false);
        }
    };

    return (
        <>
            <PageHeader title="Bill Payments" subtitle="Electricity, mobile, broadband and more" />
            {message && <div className={`alert ${message.ok ? 'alert-success' : 'alert-danger'}`} role="alert">{message.text}</div>}
            <div className="row g-4">
                <div className="col-12 col-lg-7">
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
                                    <div className="col-md-3">
                                        <label className="form-label" htmlFor="pay-amount">Amount (₹)</label>
                                        <input id="pay-amount" type="number" min="1" step="0.01" required className="form-control"
                                            value={form.amount} onChange={(e) => setForm({ ...form, amount: e.target.value })} />
                                    </div>
                                    <div className="col-md-3">
                                        <button type="submit" className="btn btn-accent w-100" disabled={busy}>{busy ? 'Paying…' : `Pay ${billerName}`}</button>
                                    </div>
                                </form>
                            )}
                        </div>
                    </div>
                </div>
                <div className="col-12 col-lg-5">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Scheduled payments</h2><span className="cb-pill muted">{payments.length}</span></div>
                        {payments.length === 0 ? <div className="cb-empty">No bill payments yet.</div> : (
                            <table className="table cb-table">
                                <tbody>
                                    {payments.map((p) => (
                                        <tr key={p.id}>
                                            <td><div className="fw-semibold">Payment #{p.id}</div>
                                                <div className="text-muted-cb small">{maskNumber(accounts.find((a) => a.id === p.accountId)?.accountNumber)}</div></td>
                                            <td><span className={`cb-pill ${p.status === 'SCHEDULED' ? 'warn' : ''}`}>{titleCase(p.status)}</span></td>
                                            <td className="text-end fw-bold">{formatCurrency(p.amount)}</td>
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
