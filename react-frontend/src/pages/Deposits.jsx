import React, { useState } from 'react';
import { PiggyBank, Calculator } from 'lucide-react';
import PageHeader from '../layout/PageHeader';
import { DemoBadge } from '../layout/Status';
import { deposits } from '../data/demoData';
import { fdMaturity } from '../utils/finance';
import { formatCurrency, formatDate } from '../utils/format';

const Deposits = () => {
    const [calc, setCalc] = useState({ amount: 100000, rate: 7.1, months: 24 });
    const maturity = fdMaturity(calc.amount, calc.rate, calc.months);
    const total = deposits.filter((d) => !d.monthly).reduce((s, d) => s + d.amount, 0);
    const set = (k) => (e) => setCalc({ ...calc, [k]: e.target.value });

    return (
        <>
            <PageHeader title="Deposits" subtitle="Fixed and recurring deposits" actions={<DemoBadge />} />
            <div className="row g-4">
                <div className="col-12 col-xl-7">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Your deposits</h2><span className="text-muted-cb small">Fixed deposits {formatCurrency(total, { short: true })}</span></div>
                        <div className="table-responsive">
                            <table className="table cb-table">
                                <thead><tr><th>Deposit</th><th>Rate</th><th>Matures</th><th className="text-end">Amount</th></tr></thead>
                                <tbody>
                                    {deposits.map((d) => (
                                        <tr key={d.id}>
                                            <td><div className="d-flex align-items-center gap-2"><span className="cb-stat-icon"><PiggyBank size={18} /></span>
                                                <div><div className="fw-semibold">{d.type}</div><div className="text-muted-cb small">{d.tenureMonths} months · opened {formatDate(d.opened)}</div></div></div></td>
                                            <td>{d.rate}%</td>
                                            <td>{formatDate(d.maturity)}</td>
                                            <td className="text-end fw-bold">{formatCurrency(d.amount)}{d.monthly && <span className="text-muted-cb fw-normal small"> /month</span>}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    </div>
                </div>
                <div className="col-12 col-xl-5">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2><Calculator size={17} className="me-2" />FD calculator</h2></div>
                        <div className="cb-card-body">
                            <label className="form-label" htmlFor="fd-amount">Deposit amount (₹)</label>
                            <input id="fd-amount" type="number" className="form-control mb-3" min="1000" value={calc.amount} onChange={set('amount')} />
                            <div className="row g-3 mb-3">
                                <div className="col-6">
                                    <label className="form-label" htmlFor="fd-rate">Rate (% p.a.)</label>
                                    <input id="fd-rate" type="number" step="0.05" className="form-control" value={calc.rate} onChange={set('rate')} />
                                </div>
                                <div className="col-6">
                                    <label className="form-label" htmlFor="fd-months">Tenure (months)</label>
                                    <input id="fd-months" type="number" className="form-control" value={calc.months} onChange={set('months')} />
                                </div>
                            </div>
                            <div className="p-3 rounded-3" style={{ background: 'var(--cb-teal-soft)' }}>
                                <div className="d-flex justify-content-between"><span>Maturity value</span><strong data-testid="fd-maturity">{formatCurrency(maturity)}</strong></div>
                                <div className="d-flex justify-content-between small text-muted-cb"><span>Interest earned</span><span>{formatCurrency(Math.max(0, maturity - Number(calc.amount)))}</span></div>
                            </div>
                            <p className="small text-muted-cb mt-2 mb-0">Compounded quarterly. Final rates depend on the day you book.</p>
                        </div>
                    </div>
                </div>
            </div>
        </>
    );
};

export default Deposits;
