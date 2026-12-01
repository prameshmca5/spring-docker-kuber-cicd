import React, { useContext, useState } from 'react';
import { Plus, Wallet, Copy } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { errorMessage, formatCurrency, formatDate, titleCase } from '../utils/format';

const TYPES = ['SAVINGS', 'CURRENT', 'SALARY'];

const Accounts = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data: accounts, reload } = useAsync(() => BankingService.getAccounts(user?.userId), String(user?.userId));
    const [showForm, setShowForm] = useState(false);
    const [form, setForm] = useState({ accountType: 'SAVINGS', initialDeposit: '' });
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState(null);

    const open = async (e) => {
        e.preventDefault();
        setBusy(true);
        setMessage(null);
        try {
            // The owner is the signed-in user (the gateway tells account-service who that is).
            const account = await BankingService.openAccount({
                accountType: form.accountType,
                initialDeposit: form.initialDeposit === '' ? 0 : Number(form.initialDeposit),
            });
            setMessage({ ok: true, text: `${titleCase(account.accountType)} account ${account.accountNumber} is open.` });
            setShowForm(false);
            setForm({ accountType: 'SAVINGS', initialDeposit: '' });
            reload();
        } catch (err) {
            setMessage({ ok: false, text: errorMessage(err, 'Could not open the account.') });
        } finally {
            setBusy(false);
        }
    };

    return (
        <>
            <PageHeader title="Accounts" subtitle="Your savings, current and salary accounts"
                actions={<button type="button" className="btn btn-primary" onClick={() => setShowForm((v) => !v)}><Plus size={16} className="me-1" />Open account</button>} />

            {message && <div className={`alert ${message.ok ? 'alert-success' : 'alert-danger'}`} role="alert">{message.text}</div>}

            {showForm && (
                <form className="cb-card cb-card-body mb-4" onSubmit={open} aria-label="Open account">
                    <h2 className="h6 mb-3">Open a new account</h2>
                    <div className="row g-3 align-items-end">
                        <div className="col-md-4">
                            <label className="form-label" htmlFor="acc-type">Account type</label>
                            <select id="acc-type" className="form-select" value={form.accountType}
                                onChange={(e) => setForm({ ...form, accountType: e.target.value })}>
                                {TYPES.map((t) => <option key={t} value={t}>{titleCase(t)}</option>)}
                            </select>
                        </div>
                        <div className="col-md-4">
                            <label className="form-label" htmlFor="acc-deposit">Opening deposit (₹)</label>
                            <input id="acc-deposit" type="number" min="0" step="0.01" className="form-control" placeholder="0"
                                value={form.initialDeposit} onChange={(e) => setForm({ ...form, initialDeposit: e.target.value })} />
                        </div>
                        <div className="col-md-4 d-flex gap-2">
                            <button type="submit" className="btn btn-accent" disabled={busy}>{busy ? 'Opening…' : 'Open account'}</button>
                            <button type="button" className="btn btn-light border" onClick={() => setShowForm(false)}>Cancel</button>
                        </div>
                    </div>
                </form>
            )}

            {loading && <Loading />}
            {error && <ErrorBox message={error} />}
            {accounts && accounts.length === 0 && (
                <div className="cb-card cb-empty"><Wallet size={36} className="mb-2" /><div>You don't have an account yet. Open one to get started.</div></div>
            )}
            {accounts && accounts.length > 0 && (
                <div className="row g-4">
                    {accounts.map((a) => (
                        <div key={a.id} className="col-12 col-md-6 col-xl-4">
                            <div className="cb-card h-100">
                                <div className="cb-card-body">
                                    <div className="d-flex justify-content-between align-items-start mb-3">
                                        <span className="cb-pill">{titleCase(a.accountType)}</span>
                                        <span className="text-muted-cb small">Opened {formatDate(a.createdAt)}</span>
                                    </div>
                                    <div className="text-muted-cb small">Available balance</div>
                                    <div className="cb-stat-value mb-3">{formatCurrency(a.balance)}</div>
                                    <div className="d-flex justify-content-between align-items-center border-top pt-3">
                                        <div>
                                            <div className="text-muted-cb small">Account number</div>
                                            <div className="fw-semibold font-monospace">{a.accountNumber || '-'}</div>
                                        </div>
                                        {a.accountNumber && navigator.clipboard && (
                                            <button type="button" className="cb-icon-btn" aria-label={`Copy ${a.accountNumber}`}
                                                onClick={() => navigator.clipboard.writeText(a.accountNumber)}>
                                                <Copy size={16} />
                                            </button>
                                        )}
                                    </div>
                                </div>
                            </div>
                        </div>
                    ))}
                </div>
            )}
        </>
    );
};

export default Accounts;
