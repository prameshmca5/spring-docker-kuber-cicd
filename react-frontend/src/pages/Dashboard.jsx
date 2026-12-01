import React, { useContext } from 'react';
import { Link } from 'react-router-dom';
import { Wallet, ArrowUpRight, ArrowDownLeft, ArrowLeftRight, Receipt, Plus, PiggyBank, HandCoins, CreditCard, FileText, ChevronRight } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import { Loading, ErrorBox } from '../layout/Status';
import { formatCurrency, formatDate, greeting, maskNumber, titleCase } from '../utils/format';
import { offers } from '../data/demoData';
import TransactionRow from './TransactionRow';
import { spendingByMonth } from '../utils/insights';

const Dashboard = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data } = useAsync(async () => {
        const accounts = await BankingService.getAccounts(user?.userId);
        const transactions = await BankingService.getTransactions(accounts.map((a) => a.id));
        return { accounts, transactions };
    }, String(user?.userId));

    if (loading) return <Loading label="Loading your accounts…" />;
    if (error) return <ErrorBox message={error} />;

    const { accounts, transactions } = data;
    const total = accounts.reduce((s, a) => s + (a.balance || 0), 0);
    const now = new Date();
    const thisMonth = transactions.filter((t) => {
        const d = new Date(t.timestamp);
        return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear();
    });
    const inflow = thisMonth.filter((t) => t.type === 'CREDIT').reduce((s, t) => s + t.amount, 0);
    const outflow = thisMonth.filter((t) => t.type === 'DEBIT').reduce((s, t) => s + t.amount, 0);
    const months = spendingByMonth(transactions, now);
    const peak = Math.max(1, ...months.map((m) => m.total));
    const accountNumbers = Object.fromEntries(accounts.map((a) => [a.id, a.accountNumber]));

    return (
        <div className="d-flex flex-column gap-4">
            <section className="cb-hero">
                <div className="d-flex flex-wrap justify-content-between align-items-end gap-3">
                    <div>
                        <div className="opacity-75">{greeting(now)},</div>
                        <h1 className="h3 fw-bold mb-3">{user?.username || 'Customer'}</h1>
                        <div className="opacity-75 small text-uppercase" style={{ letterSpacing: '.08em' }}>Total balance</div>
                        <div className="display-6 fw-bold">{formatCurrency(total)}</div>
                        <div className="opacity-75 small mt-1">across {accounts.length} {accounts.length === 1 ? 'account' : 'accounts'}</div>
                    </div>
                    <div className="d-flex gap-2">
                        <Link to="/dashboard/transfers" className="btn btn-accent px-4"><ArrowLeftRight size={16} className="me-2" />Transfer</Link>
                        <Link to="/dashboard/accounts" className="btn btn-outline-light px-4"><Plus size={16} className="me-2" />Open account</Link>
                    </div>
                </div>
            </section>

            {accounts.length === 0 && (
                <div className="cb-card cb-card-body d-flex flex-wrap align-items-center justify-content-between gap-3">
                    <div>
                        <h2 className="h5 mb-1">Open your first account</h2>
                        <p className="text-muted-cb mb-0">Start with a Savings account. It takes a few seconds.</p>
                    </div>
                    <Link to="/dashboard/accounts" className="btn btn-primary">Open account</Link>
                </div>
            )}

            <div className="row g-3">
                {[
                    { label: 'Accounts', value: accounts.length, icon: Wallet },
                    { label: 'Money in (this month)', value: formatCurrency(inflow, { short: true }), icon: ArrowDownLeft, cls: 'text-credit' },
                    { label: 'Money out (this month)', value: formatCurrency(outflow, { short: true }), icon: ArrowUpRight, cls: 'text-debit' },
                    { label: 'Transactions', value: transactions.length, icon: FileText },
                ].map(({ label, value, icon: Icon, cls }) => (
                    <div key={label} className="col-6 col-xl-3">
                        <div className="cb-card cb-stat h-100 d-flex justify-content-between align-items-start">
                            <div>
                                <div className="cb-stat-label">{label}</div>
                                <div className={`cb-stat-value ${cls || ''}`}>{value}</div>
                            </div>
                            <span className="cb-stat-icon d-none d-sm-grid"><Icon size={20} /></span>
                        </div>
                    </div>
                ))}
            </div>

            <div className="row g-4">
                <div className="col-12 col-xl-8 d-flex flex-column gap-4">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Quick actions</h2></div>
                        <div className="cb-card-body">
                            <div className="cb-quick">
                                <Link to="/dashboard/transfers"><ArrowLeftRight size={22} />Send money</Link>
                                <Link to="/dashboard/payments"><Receipt size={22} />Pay bills</Link>
                                <Link to="/dashboard/cards"><CreditCard size={22} />Cards</Link>
                                <Link to="/dashboard/deposits"><PiggyBank size={22} />Open FD</Link>
                                <Link to="/dashboard/loans"><HandCoins size={22} />Loans</Link>
                                <Link to="/dashboard/transactions"><FileText size={22} />Statement</Link>
                            </div>
                        </div>
                    </div>

                    <div className="cb-card">
                        <div className="cb-card-head">
                            <h2>Recent transactions</h2>
                            <Link to="/dashboard/transactions" className="small fw-semibold text-decoration-none">View all <ChevronRight size={14} /></Link>
                        </div>
                        {transactions.length === 0 ? (
                            <div className="cb-empty">No transactions yet. Transfers and deposits will appear here.</div>
                        ) : (
                            <div className="table-responsive">
                                <table className="table cb-table">
                                    <tbody>
                                        {transactions.slice(0, 6).map((t) => (
                                            <TransactionRow key={t.id} tx={t} accountNumber={accountNumbers[t.accountId]} />
                                        ))}
                                    </tbody>
                                </table>
                            </div>
                        )}
                    </div>
                </div>

                <div className="col-12 col-xl-4 d-flex flex-column gap-4">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>My accounts</h2></div>
                        <div className="cb-card-body d-flex flex-column gap-3">
                            {accounts.length === 0 && <div className="text-muted-cb small">No accounts yet.</div>}
                            {accounts.map((a) => (
                                <div key={a.id} className="d-flex justify-content-between align-items-center">
                                    <div>
                                        <div className="fw-semibold">{titleCase(a.accountType)}</div>
                                        <div className="text-muted-cb small">{maskNumber(a.accountNumber)}</div>
                                    </div>
                                    <div className="fw-bold">{formatCurrency(a.balance)}</div>
                                </div>
                            ))}
                        </div>
                    </div>

                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Spending, last 6 months</h2></div>
                        <div className="cb-card-body">
                            <div className="cb-bars" aria-label="Spending by month">
                                {months.map((m) => (
                                    <div key={m.label} title={`${m.label}: ${formatCurrency(m.total)}`}>
                                        <span className="bar" style={{ height: `${Math.round((m.total / peak) * 100)}%` }} />
                                        <small>{m.label}</small>
                                    </div>
                                ))}
                            </div>
                        </div>
                    </div>

                    {offers.map((o) => (
                        <Link key={o.id} to={o.to} className="cb-card cb-card-body text-decoration-none" style={{ borderLeft: '4px solid var(--cb-gold)' }}>
                            <div className="fw-semibold text-dark">{o.title}</div>
                            <div className="text-muted-cb small">{o.text}</div>
                        </Link>
                    ))}
                    <div className="text-muted-cb small">Last updated {formatDate(now, true)}</div>
                </div>
            </div>
        </div>
    );
};

export default Dashboard;
