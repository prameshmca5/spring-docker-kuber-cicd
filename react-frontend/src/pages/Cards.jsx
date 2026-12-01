import React, { useState } from 'react';
import { Snowflake, Lock, Globe } from 'lucide-react';
import PageHeader from '../layout/PageHeader';
import { DemoBadge } from '../layout/Status';
import { cards } from '../data/demoData';
import { formatCurrency, formatDate } from '../utils/format';

const Cards = () => {
    const [frozen, setFrozen] = useState({});
    const [online, setOnline] = useState(() => Object.fromEntries(cards.map((c) => [c.id, true])));

    return (
        <>
            <PageHeader title="Cards" subtitle="Debit and credit cards, limits and controls" actions={<DemoBadge />} />
            <div className="row g-4">
                {cards.map((c) => {
                    const pct = Math.round((c.used / c.limit) * 100);
                    return (
                        <div key={c.id} className="col-12 col-md-6 col-xl-4">
                            <div className={`cb-bankcard ${c.theme}${frozen[c.id] ? ' frozen' : ''} mb-3`} data-testid={`card-${c.id}`}>
                                <div className="d-flex justify-content-between"><span className="fw-semibold">{c.name}</span><span className="fw-bold">{c.network}</span></div>
                                <div className="cb-chip" />
                                <div className="num">{c.number}</div>
                                <div className="d-flex justify-content-between small"><span>{c.type} card</span><span>Valid thru {c.expiry}</span></div>
                            </div>
                            <div className="cb-card cb-card-body">
                                <div className="d-flex justify-content-between small mb-1">
                                    <span className="text-muted-cb">{c.type === 'Credit' ? 'Credit used' : 'Spent this month'}</span>
                                    <span className="fw-semibold">{formatCurrency(c.used, { short: true })} / {formatCurrency(c.limit, { short: true })}</span>
                                </div>
                                <div className="cb-progress mb-3"><span style={{ width: `${pct}%` }} /></div>
                                {c.dueDate && (
                                    <div className="d-flex justify-content-between small mb-3">
                                        <span className="text-muted-cb">Minimum due {formatCurrency(c.minDue)}</span>
                                        <span className="fw-semibold">by {formatDate(c.dueDate)}</span>
                                    </div>
                                )}
                                <div className="form-check form-switch mb-2">
                                    <input className="form-check-input" type="checkbox" id={`freeze-${c.id}`} checked={!!frozen[c.id]}
                                        onChange={() => setFrozen({ ...frozen, [c.id]: !frozen[c.id] })} />
                                    <label className="form-check-label" htmlFor={`freeze-${c.id}`}><Snowflake size={14} className="me-1" />Freeze card</label>
                                </div>
                                <div className="form-check form-switch">
                                    <input className="form-check-input" type="checkbox" id={`online-${c.id}`} checked={online[c.id]}
                                        onChange={() => setOnline({ ...online, [c.id]: !online[c.id] })} />
                                    <label className="form-check-label" htmlFor={`online-${c.id}`}><Globe size={14} className="me-1" />Online payments</label>
                                </div>
                                {frozen[c.id] && <div className="small text-debit mt-2"><Lock size={13} className="me-1" />Card frozen: all payments are blocked.</div>}
                            </div>
                        </div>
                    );
                })}
            </div>
        </>
    );
};

export default Cards;
