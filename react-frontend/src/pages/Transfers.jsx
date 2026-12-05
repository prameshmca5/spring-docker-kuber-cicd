import React, { useContext, useState } from 'react';
import { Link } from 'react-router-dom';
import { Send, CircleCheck, ShieldCheck, ShieldAlert, Gauge } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { errorDetails, errorMessage, formatCurrency, formatDate, maskNumber, newKey, titleCase } from '../utils/format';
import { LIMITS } from '../utils/finance';

const empty = { fromAccountId: '', toAccountNumber: '', amount: '', description: '' };

const Transfers = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data, reload } = useAsync(async () => ({
        accounts: await BankingService.getAccounts(user?.userId),
        history: await BankingService.getTransferHistory(20),
    }), String(user?.userId));
    const [form, setForm] = useState(empty);
    const [step, setStep] = useState('edit'); // edit → review → done
    const [busy, setBusy] = useState(false);
    const [problem, setProblem] = useState(null); // { text, reasons[] }
    const [receipt, setReceipt] = useState(null);
    const [key, setKey] = useState(null);

    if (loading) return <Loading />;
    if (error) return <ErrorBox message={error} />;

    const { accounts, history } = data;
    const from = accounts.find((a) => String(a.id) === String(form.fromAccountId)) || accounts[0];
    const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

    const review = (e) => {
        e.preventDefault();
        setProblem(null);
        if (Number(form.amount) > (from?.balance ?? 0)) {
            setProblem({ text: `Amount is more than the available balance (${formatCurrency(from?.balance)}).`, reasons: [] });
            return;
        }
        setKey(newKey());           // one key per confirmed transfer; a retry reuses it
        setStep('review');
    };

    const send = async () => {
        setBusy(true);
        setProblem(null);
        try {
            const updated = await BankingService.transfer({
                fromAccountId: from.id,
                toAccountNumber: form.toAccountNumber.trim(),
                amount: Number(form.amount),
                description: form.description.trim() || null,
            }, key);
            setReceipt({ ...form, from: from.accountNumber, balance: updated.balance });
            setStep('done');
            reload();
        } catch (err) {
            setProblem({ text: errorMessage(err, 'The transfer failed. No money was moved.'), reasons: errorDetails(err) });
            setStep('edit');
            if (err?.response?.status === 422) reload();     // a blocked attempt now shows in the history
        } finally {
            setBusy(false);
        }
    };

    if (accounts.length === 0) {
        return (
            <>
                <PageHeader title="Transfers" subtitle="Send money to any CloudBank account" />
                <div className="cb-card cb-empty">You need an account to send money. <Link to="/dashboard/accounts">Open one</Link>.</div>
            </>
        );
    }
    const limits = LIMITS[from.accountType] || LIMITS.SAVINGS;

    return (
        <>
            <PageHeader title="Transfers" subtitle="Send money to any CloudBank account, instantly" />
            <div className="row g-4">
                <div className="col-12 col-lg-7 d-flex flex-column gap-4">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>{step === 'done' ? 'Transfer complete' : 'New transfer'}</h2></div>
                        <div className="cb-card-body">
                            {problem && (
                                <div className="alert alert-danger" role="alert">
                                    <div className="fw-semibold">{problem.text}</div>
                                    {problem.reasons.length > 0 && (
                                        <ul className="mb-0 mt-1 small">{problem.reasons.map((r) => <li key={r}>{r}</li>)}</ul>
                                    )}
                                </div>
                            )}

                            {step === 'edit' && (
                                <form onSubmit={review} aria-label="Transfer form">
                                    <div className="mb-3">
                                        <label className="form-label" htmlFor="tf-from">From account</label>
                                        <select id="tf-from" className="form-select" value={from.id} onChange={set('fromAccountId')}>
                                            {accounts.map((a) => (
                                                <option key={a.id} value={a.id}>{titleCase(a.accountType)} {maskNumber(a.accountNumber)} · {formatCurrency(a.balance)}</option>
                                            ))}
                                        </select>
                                    </div>
                                    <div className="mb-3">
                                        <label className="form-label" htmlFor="tf-to">To account number</label>
                                        <input id="tf-to" className="form-control font-monospace" placeholder="CB0000000000" required
                                            pattern="\s*CB\d{10}\s*" title="CB followed by 10 digits" value={form.toAccountNumber} onChange={set('toAccountNumber')} />
                                    </div>
                                    <div className="row g-3 mb-3">
                                        <div className="col-sm-5">
                                            <label className="form-label" htmlFor="tf-amount">Amount (₹)</label>
                                            <input id="tf-amount" type="number" min="1" step="0.01" className="form-control" required
                                                value={form.amount} onChange={set('amount')} />
                                        </div>
                                        <div className="col-sm-7">
                                            <label className="form-label" htmlFor="tf-note">Remarks (optional)</label>
                                            <input id="tf-note" className="form-control" maxLength={140} placeholder="e.g. Rent December"
                                                value={form.description} onChange={set('description')} />
                                        </div>
                                    </div>
                                    <button type="submit" className="btn btn-primary px-4">Continue</button>
                                </form>
                            )}

                            {step === 'review' && (
                                <div>
                                    <dl className="row mb-4">
                                        <dt className="col-5 text-muted-cb fw-normal">From</dt><dd className="col-7">{from.accountNumber}</dd>
                                        <dt className="col-5 text-muted-cb fw-normal">To</dt><dd className="col-7">{form.toAccountNumber.trim()}</dd>
                                        <dt className="col-5 text-muted-cb fw-normal">Amount</dt><dd className="col-7 fw-bold">{formatCurrency(form.amount)}</dd>
                                        <dt className="col-5 text-muted-cb fw-normal">Remarks</dt><dd className="col-7">{form.description.trim() || '-'}</dd>
                                    </dl>
                                    <div className="d-flex gap-2">
                                        <button type="button" className="btn btn-accent px-4" onClick={send} disabled={busy}>
                                            <Send size={16} className="me-2" />{busy ? 'Sending…' : 'Confirm and send'}
                                        </button>
                                        <button type="button" className="btn btn-light border" onClick={() => setStep('edit')} disabled={busy}>Edit</button>
                                    </div>
                                </div>
                            )}

                            {step === 'done' && receipt && (
                                <div className="text-center py-3">
                                    <CircleCheck size={52} className="text-credit mb-3" />
                                    <h3 className="h4">{formatCurrency(receipt.amount)} sent</h3>
                                    <p className="text-muted-cb">to {receipt.toAccountNumber.trim()} from {receipt.from}. New balance {formatCurrency(receipt.balance)}.</p>
                                    <button type="button" className="btn btn-primary" onClick={() => { setForm(empty); setReceipt(null); setStep('edit'); }}>
                                        Make another transfer
                                    </button>
                                </div>
                            )}
                        </div>
                    </div>

                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Recent transfers</h2></div>
                        {history.length === 0 ? <div className="cb-empty">No transfers yet.</div> : (
                            <table className="table cb-table" aria-label="Recent transfers">
                                <tbody>
                                    {history.map((m) => (
                                        <tr key={m.id}>
                                            <td>
                                                <div className="fw-semibold">{m.kind === 'TRANSFER' ? `To ${m.toAccountNumber}` : titleCase(m.kind)}
                                                    {m.description ? <span className="text-muted-cb fw-normal"> · {m.description}</span> : null}</div>
                                                <div className="text-muted-cb small">{formatDate(m.createdAt, true)}</div>
                                                {m.reasons.length > 0 && <div className="small text-debit">{m.reasons.join('; ')}</div>}
                                            </td>
                                            <td><span className={`cb-pill ${m.status === 'BLOCKED' ? 'warn' : ''}`}>{titleCase(m.status)}</span></td>
                                            <td className="text-end fw-bold">{formatCurrency(m.amount)}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        )}
                    </div>
                </div>
                <div className="col-12 col-lg-5 d-flex flex-column gap-4">
                    <div className="cb-card cb-card-body">
                        <div className="d-flex gap-3">
                            <span className="cb-stat-icon"><Gauge size={20} /></span>
                            <div>
                                <div className="fw-semibold">Limits for this {titleCase(from.accountType).toLowerCase()} account</div>
                                <div className="small">Per transfer {formatCurrency(limits.perTransfer, { short: true })} · per day {formatCurrency(limits.daily, { short: true })}</div>
                                <div className="text-muted-cb small">First transfer to a new payee: up to ₹50,000.</div>
                            </div>
                        </div>
                    </div>
                    <div className="cb-card cb-card-body">
                        <div className="d-flex gap-3">
                            <span className="cb-stat-icon"><ShieldCheck size={20} /></span>
                            <div>
                                <div className="fw-semibold">Safe transfers</div>
                                <div className="text-muted-cb small">Check the account number before you confirm. Unusual transfers are blocked and shown here with the reason; nothing is debited.</div>
                            </div>
                        </div>
                    </div>
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Your accounts</h2></div>
                        <div className="cb-card-body d-flex flex-column gap-2">
                            {accounts.map((a) => (
                                <div key={a.id} className="d-flex justify-content-between">
                                    <span>{titleCase(a.accountType)} <span className="text-muted-cb font-monospace small">{a.accountNumber}</span></span>
                                    <strong>{formatCurrency(a.balance)}</strong>
                                </div>
                            ))}
                        </div>
                    </div>
                    {history.some((m) => m.status === 'BLOCKED') && (
                        <div className="cb-card cb-card-body small d-flex gap-2"><ShieldAlert size={18} className="text-warning" />Blocked transfers moved no money.</div>
                    )}
                </div>
            </div>
        </>
    );
};

export default Transfers;
