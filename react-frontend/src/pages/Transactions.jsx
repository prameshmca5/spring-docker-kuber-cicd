import React, { useContext, useState } from 'react';
import { Download, FileText } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { formatCurrency, maskNumber, titleCase } from '../utils/format';
import TransactionRow from './TransactionRow';
import { toCsv } from '../utils/insights';

const Transactions = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data } = useAsync(async () => {
        const accounts = await BankingService.getAccounts(user?.userId);
        return { accounts, transactions: await BankingService.getTransactions(accounts.map((a) => a.id)) };
    }, String(user?.userId));
    const [filter, setFilter] = useState({ account: 'all', type: 'all', text: '' });

    if (loading) return <Loading />;
    if (error) return <ErrorBox message={error} />;

    const numbers = Object.fromEntries(data.accounts.map((a) => [a.id, a.accountNumber]));
    const text = filter.text.trim().toLowerCase();
    const rows = data.transactions.filter((t) =>
        (filter.account === 'all' || String(t.accountId) === filter.account)
        && (filter.type === 'all' || t.type === filter.type)
        && (!text || String(t.description || '').toLowerCase().includes(text)));
    const credits = rows.filter((t) => t.type === 'CREDIT').reduce((s, t) => s + t.amount, 0);
    const debits = rows.filter((t) => t.type === 'DEBIT').reduce((s, t) => s + t.amount, 0);

    const download = () => {
        const url = URL.createObjectURL(new Blob([toCsv(rows, numbers)], { type: 'text/csv' }));
        const a = document.createElement('a');
        a.href = url;
        a.download = 'statement.csv';
        a.click();
        URL.revokeObjectURL(url);
    };

    return (
        <>
            <PageHeader title="Transactions" subtitle="Statement of all your accounts"
                actions={<button type="button" className="btn btn-light border" onClick={download} disabled={rows.length === 0}><Download size={16} className="me-1" />Download CSV</button>} />
            <div className="cb-card">
                <div className="cb-card-body border-bottom">
                    <div className="row g-2">
                        <div className="col-md-4">
                            <select className="form-select" aria-label="Account" value={filter.account} onChange={(e) => setFilter({ ...filter, account: e.target.value })}>
                                <option value="all">All accounts</option>
                                {data.accounts.map((a) => <option key={a.id} value={String(a.id)}>{titleCase(a.accountType)} {maskNumber(a.accountNumber)}</option>)}
                            </select>
                        </div>
                        <div className="col-md-3">
                            <select className="form-select" aria-label="Type" value={filter.type} onChange={(e) => setFilter({ ...filter, type: e.target.value })}>
                                <option value="all">Credits and debits</option>
                                <option value="CREDIT">Credits only</option>
                                <option value="DEBIT">Debits only</option>
                            </select>
                        </div>
                        <div className="col-md-5">
                            <input className="form-control" placeholder="Search description" aria-label="Search description"
                                value={filter.text} onChange={(e) => setFilter({ ...filter, text: e.target.value })} />
                        </div>
                    </div>
                    <div className="d-flex gap-4 mt-3 small">
                        <span>{rows.length} transactions</span>
                        <span className="text-credit">In {formatCurrency(credits)}</span>
                        <span className="text-debit">Out {formatCurrency(debits)}</span>
                    </div>
                </div>
                {rows.length === 0 ? (
                    <div className="cb-empty"><FileText size={32} className="mb-2" /><div>No transactions match.</div></div>
                ) : (
                    <div className="table-responsive">
                        <table className="table cb-table">
                            <tbody>{rows.map((t) => <TransactionRow key={t.id} tx={t} accountNumber={numbers[t.accountId]} />)}</tbody>
                        </table>
                    </div>
                )}
            </div>
        </>
    );
};

export default Transactions;
