import React, { useState } from 'react';
import { Headphones, Mail, Phone, ChevronDown } from 'lucide-react';
import PageHeader from '../layout/PageHeader';
import { faqs } from '../data/demoData';

const Support = () => {
    const [open, setOpen] = useState(0);
    const [form, setForm] = useState({ topic: 'Transfers', message: '' });
    const [ticket, setTicket] = useState(null);

    const send = (e) => {
        e.preventDefault();
        setTicket(`SR${String(Date.now()).slice(-7)}`);
        setForm({ ...form, message: '' });
    };

    return (
        <>
            <PageHeader title="Help & Support" subtitle="Answers to common questions, or ask us" />
            <div className="row g-4">
                <div className="col-12 col-lg-7">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2>Frequently asked questions</h2></div>
                        {faqs.map((f, i) => (
                            <div key={f.q} className="border-bottom">
                                <button type="button" className="btn w-100 text-start d-flex justify-content-between align-items-center px-4 py-3 fw-semibold"
                                    aria-expanded={open === i} onClick={() => setOpen(open === i ? -1 : i)}>
                                    {f.q}<ChevronDown size={18} style={{ transform: open === i ? 'rotate(180deg)' : 'none' }} />
                                </button>
                                {open === i && <div className="px-4 pb-3 text-muted-cb">{f.a}</div>}
                            </div>
                        ))}
                    </div>
                </div>
                <div className="col-12 col-lg-5 d-flex flex-column gap-4">
                    <form className="cb-card" onSubmit={send} aria-label="Contact support">
                        <div className="cb-card-head"><h2><Headphones size={17} className="me-2" />Raise a request</h2></div>
                        <div className="cb-card-body">
                            {ticket && <div className="alert alert-success" role="alert">Request {ticket} created. We'll reply within one working day.</div>}
                            <label className="form-label" htmlFor="sp-topic">Topic</label>
                            <select id="sp-topic" className="form-select mb-3" value={form.topic} onChange={(e) => setForm({ ...form, topic: e.target.value })}>
                                {['Transfers', 'Accounts', 'Cards', 'Loans', 'Other'].map((t) => <option key={t}>{t}</option>)}
                            </select>
                            <label className="form-label" htmlFor="sp-message">How can we help?</label>
                            <textarea id="sp-message" className="form-control mb-3" rows={4} required value={form.message}
                                onChange={(e) => setForm({ ...form, message: e.target.value })} />
                            <button type="submit" className="btn btn-primary">Send request</button>
                        </div>
                    </form>
                    <div className="cb-card cb-card-body d-flex flex-column gap-2 small">
                        <div><Phone size={15} className="me-2" />1800 000 0000 (24×7, toll-free)</div>
                        <div><Mail size={15} className="me-2" />support@cloudbank.example</div>
                    </div>
                </div>
            </div>
        </>
    );
};

export default Support;
