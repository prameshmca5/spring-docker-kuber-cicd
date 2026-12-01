import React, { useState } from 'react';
import { HandCoins, Calculator } from 'lucide-react';
import PageHeader from '../layout/PageHeader';
import { DemoBadge } from '../layout/Status';
import { loans, loanProducts } from '../data/demoData';
import { emi } from '../utils/finance';
import { formatCurrency, formatDate } from '../utils/format';

const Loans = () => {
    const [calc, setCalc] = useState({ product: loanProducts[0].type, amount: 500000, rate: loanProducts[0].rate, months: 36 });
    const [applied, setApplied] = useState('');
    const monthly = emi(calc.amount, calc.rate, calc.months);
    const totalPay = monthly * Number(calc.months);
    const set = (k) => (e) => setCalc({ ...calc, [k]: e.target.value });
    const choose = (e) => {
        const p = loanProducts.find((x) => x.type === e.target.value);
        setCalc({ ...calc, product: p.type, rate: p.rate });
    };

    return (
        <>
            <PageHeader title="Loans" subtitle="Your loans, EMIs and new loan offers" actions={<DemoBadge />} />
            <div className="row g-4 mb-4">
                {loans.map((l) => {
                    const pct = Math.round((l.paidMonths / l.tenureMonths) * 100);
                    return (
                        <div key={l.id} className="col-12 col-md-6">
                            <div className="cb-card cb-card-body h-100">
                                <div className="d-flex justify-content-between align-items-start mb-3">
                                    <div className="d-flex gap-2 align-items-center"><span className="cb-stat-icon"><HandCoins size={18} /></span>
                                        <div><div className="fw-semibold">{l.type}</div><div className="text-muted-cb small">{l.rate}% p.a. · {l.tenureMonths} months</div></div></div>
                                    <span className="cb-pill warn">EMI due {formatDate(l.nextDue)}</span>
                                </div>
                                <div className="row text-center mb-3">
                                    <div className="col"><div className="text-muted-cb small">Outstanding</div><div className="fw-bold">{formatCurrency(l.outstanding, { short: true })}</div></div>
                                    <div className="col"><div className="text-muted-cb small">Monthly EMI</div><div className="fw-bold">{formatCurrency(l.emi, { short: true })}</div></div>
                                    <div className="col"><div className="text-muted-cb small">Sanctioned</div><div className="fw-bold">{formatCurrency(l.principal, { short: true })}</div></div>
                                </div>
                                <div className="d-flex justify-content-between small mb-1"><span className="text-muted-cb">Repaid</span><span>{l.paidMonths} of {l.tenureMonths} EMIs</span></div>
                                <div className="cb-progress"><span style={{ width: `${pct}%` }} /></div>
                            </div>
                        </div>
                    );
                })}
            </div>
            <div className="cb-card">
                <div className="cb-card-head"><h2><Calculator size={17} className="me-2" />EMI calculator and apply</h2></div>
                <div className="cb-card-body">
                    {applied && <div className="alert alert-success" role="alert">{applied}</div>}
                    <div className="row g-3 align-items-end">
                        <div className="col-md-3">
                            <label className="form-label" htmlFor="ln-product">Loan type</label>
                            <select id="ln-product" className="form-select" value={calc.product} onChange={choose}>
                                {loanProducts.map((p) => <option key={p.type}>{p.type}</option>)}
                            </select>
                        </div>
                        <div className="col-md-3">
                            <label className="form-label" htmlFor="ln-amount">Amount (₹)</label>
                            <input id="ln-amount" type="number" className="form-control" value={calc.amount} onChange={set('amount')} />
                        </div>
                        <div className="col-6 col-md-2">
                            <label className="form-label" htmlFor="ln-rate">Rate (%)</label>
                            <input id="ln-rate" type="number" step="0.05" className="form-control" value={calc.rate} onChange={set('rate')} />
                        </div>
                        <div className="col-6 col-md-2">
                            <label className="form-label" htmlFor="ln-months">Months</label>
                            <input id="ln-months" type="number" className="form-control" value={calc.months} onChange={set('months')} />
                        </div>
                        <div className="col-md-2">
                            <button type="button" className="btn btn-accent w-100"
                                onClick={() => setApplied(`Application for a ${calc.product} of ${formatCurrency(calc.amount, { short: true })} received. Our team will call you.`)}>
                                Apply now
                            </button>
                        </div>
                    </div>
                    <div className="row g-3 mt-2">
                        <div className="col-md-4"><div className="p-3 rounded-3" style={{ background: 'var(--cb-teal-soft)' }}><div className="small text-muted-cb">Monthly EMI</div><div className="h5 mb-0" data-testid="emi">{formatCurrency(monthly)}</div></div></div>
                        <div className="col-md-4"><div className="p-3 rounded-3 bg-light"><div className="small text-muted-cb">Total interest</div><div className="h5 mb-0">{formatCurrency(Math.max(0, totalPay - Number(calc.amount)))}</div></div></div>
                        <div className="col-md-4"><div className="p-3 rounded-3 bg-light"><div className="small text-muted-cb">Total payable</div><div className="h5 mb-0">{formatCurrency(totalPay)}</div></div></div>
                    </div>
                </div>
            </div>
        </>
    );
};

export default Loans;
