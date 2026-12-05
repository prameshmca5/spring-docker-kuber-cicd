import React from 'react';
import { TrendingUp, TrendingDown } from 'lucide-react';
import PageHeader from '../layout/PageHeader';
import { DemoBadge } from '../layout/Status';
import { investments } from '../data/demoData';
import { formatCurrency } from '../utils/format';

const Investments = () => {
    const invested = investments.reduce((s, i) => s + i.invested, 0);
    const current = investments.reduce((s, i) => s + i.current, 0);
    const gain = current - invested;
    const byCategory = investments.reduce((m, i) => ({ ...m, [i.category]: (m[i.category] || 0) + i.current }), {});

    return (
        <>
            <PageHeader title="Investments" subtitle="Mutual funds, bonds and gold" actions={<DemoBadge />} />
            <div className="row g-3 mb-4">
                <div className="col-md-4"><div className="cb-card cb-stat"><div className="cb-stat-label">Invested</div><div className="cb-stat-value">{formatCurrency(invested, { short: true })}</div></div></div>
                <div className="col-md-4"><div className="cb-card cb-stat"><div className="cb-stat-label">Current value</div><div className="cb-stat-value">{formatCurrency(current, { short: true })}</div></div></div>
                <div className="col-md-4"><div className="cb-card cb-stat"><div className="cb-stat-label">Total returns</div>
                    <div className={`cb-stat-value ${gain >= 0 ? 'text-credit' : 'text-debit'}`}>{formatCurrency(gain, { short: true })} <span className="fs-6">({((gain / invested) * 100).toFixed(1)}%)</span></div></div></div>
            </div>
            <div className="row g-4">
                <div className="col-12 col-xl-8">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Holdings</h2></div>
                        <div className="table-responsive">
                            <table className="table cb-table">
                                <thead><tr><th>Fund</th><th>Invested</th><th>Current</th><th className="text-end">Returns</th></tr></thead>
                                <tbody>
                                    {investments.map((i) => {
                                        const g = i.current - i.invested;
                                        return (
                                            <tr key={i.id}>
                                                <td><div className="fw-semibold">{i.name}</div><span className="cb-pill muted">{i.category}</span></td>
                                                <td>{formatCurrency(i.invested, { short: true })}</td>
                                                <td>{formatCurrency(i.current, { short: true })}</td>
                                                <td className={`text-end fw-semibold ${g >= 0 ? 'text-credit' : 'text-debit'}`}>
                                                    {g >= 0 ? <TrendingUp size={15} className="me-1" /> : <TrendingDown size={15} className="me-1" />}
                                                    {((g / i.invested) * 100).toFixed(1)}%
                                                </td>
                                            </tr>
                                        );
                                    })}
                                </tbody>
                            </table>
                        </div>
                    </div>
                </div>
                <div className="col-12 col-xl-4">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Allocation</h2></div>
                        <div className="cb-card-body d-flex flex-column gap-3">
                            {Object.entries(byCategory).map(([cat, value]) => {
                                const pct = Math.round((value / current) * 100);
                                return (
                                    <div key={cat}>
                                        <div className="d-flex justify-content-between small mb-1"><span>{cat}</span><span className="fw-semibold">{pct}%</span></div>
                                        <div className="cb-progress"><span style={{ width: `${pct}%` }} /></div>
                                    </div>
                                );
                            })}
                        </div>
                    </div>
                </div>
            </div>
        </>
    );
};

export default Investments;
