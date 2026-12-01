import React from 'react';
import { Scale, CircleCheck, TriangleAlert } from 'lucide-react';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { formatCurrency, formatDate } from '../utils/format';

// Bank admins: every account balance against the double-entry ledger, and the
// ledger's own invariant (total debits = total credits). transaction-service
// also runs this hourly and logs differences as ERROR (visible in Kibana).
const LedgerHealth = () => {
    const { loading, error, data: r, reload } = useAsync(() => BankingService.getReconciliation(), 'reconciliation');

    return (
        <>
            <PageHeader title="Ledger health" subtitle="Account balances reconciled with the double-entry ledger"
                actions={<button type="button" className="btn btn-light border" onClick={reload}>Run again</button>} />
            {loading && <Loading label="Reconciling…" />}
            {error && <ErrorBox message={error} />}
            {r && (
                <div className="d-flex flex-column gap-4">
                    <div className={`cb-card cb-card-body d-flex align-items-center gap-3 ${r.ok ? '' : 'border-danger'}`}>
                        {r.ok ? <CircleCheck size={36} className="text-credit" /> : <TriangleAlert size={36} className="text-debit" />}
                        <div>
                            <div className="fs-5 fw-bold">{r.ok ? 'In balance' : 'Differences found'}</div>
                            <div className="text-muted-cb small">{r.accounts} accounts checked · {formatDate(r.checkedAt, true)}</div>
                        </div>
                    </div>
                    <div className="row g-3">
                        <div className="col-md-4"><div className="cb-card cb-stat"><div className="cb-stat-label">Total debits</div><div className="cb-stat-value">{formatCurrency(r.totalDebits)}</div></div></div>
                        <div className="col-md-4"><div className="cb-card cb-stat"><div className="cb-stat-label">Total credits</div><div className="cb-stat-value">{formatCurrency(r.totalCredits)}</div></div></div>
                        <div className="col-md-4"><div className="cb-card cb-stat"><div className="cb-stat-label">Debits = credits</div>
                            <div className={`cb-stat-value ${r.ledgerBalanced ? 'text-credit' : 'text-debit'}`}>{r.ledgerBalanced ? 'Yes' : 'No'}</div></div></div>
                    </div>
                    <div className="cb-card">
                        <div className="cb-card-head"><h2><Scale size={17} className="me-2" />Accounts that differ</h2><span className="cb-pill muted">{r.mismatches.length}</span></div>
                        {r.mismatches.length === 0 ? <div className="cb-empty">Every account balance matches the ledger.</div> : (
                            <table className="table cb-table">
                                <thead><tr><th>Account</th><th>Balance</th><th>Ledger</th><th className="text-end">Difference</th></tr></thead>
                                <tbody>
                                    {r.mismatches.map((m) => (
                                        <tr key={m.accountId}>
                                            <td className="font-monospace">{m.accountNumber}</td>
                                            <td>{formatCurrency(m.accountBalance)}</td>
                                            <td>{formatCurrency(m.ledgerBalance)}</td>
                                            <td className="text-end fw-bold text-debit">{formatCurrency(m.difference)}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        )}
                    </div>
                </div>
            )}
        </>
    );
};

export default LedgerHealth;
