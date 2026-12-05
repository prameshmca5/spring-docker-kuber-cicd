import React, { useState } from 'react';
import { UserPlus, UsersRound } from 'lucide-react';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { errorMessage, formatDate } from '../utils/format';

const empty = { firstName: '', lastName: '', email: '', phone: '', city: '' };

const Customers = () => {
    const { loading, error, data: customers, reload } = useAsync(() => BankingService.getCustomers(), 'customers');
    const [form, setForm] = useState(empty);
    const [busy, setBusy] = useState(false);
    const [message, setMessage] = useState(null);
    const [query, setQuery] = useState('');
    const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

    const create = async (e) => {
        e.preventDefault();
        setBusy(true);
        setMessage(null);
        try {
            const c = await BankingService.createCustomer({ ...form, phone: form.phone || null, city: form.city || null });
            setMessage({ ok: true, text: `Customer ${c.firstName} ${c.lastName} added (ID ${c.id}).` });
            setForm(empty);
            reload();
        } catch (err) {
            setMessage({ ok: false, text: errorMessage(err, 'Could not add the customer.') });
        } finally {
            setBusy(false);
        }
    };

    const q = query.trim().toLowerCase();
    const shown = (customers || []).filter((c) => !q || `${c.firstName} ${c.lastName} ${c.email} ${c.city || ''}`.toLowerCase().includes(q));

    return (
        <>
            <PageHeader title="Customers" subtitle="Customer records (customer-service)" />
            <div className="row g-4">
                <div className="col-12 col-xl-4">
                    <form className="cb-card" onSubmit={create} aria-label="Add customer">
                        <div className="cb-card-head"><h2><UserPlus size={17} className="me-2" />Add customer</h2></div>
                        <div className="cb-card-body">
                            {message && <div className={`alert ${message.ok ? 'alert-success' : 'alert-danger'}`} role="alert">{message.text}</div>}
                            <div className="row g-2">
                                <div className="col-6"><label className="form-label" htmlFor="cu-first">First name</label><input id="cu-first" className="form-control" required value={form.firstName} onChange={set('firstName')} /></div>
                                <div className="col-6"><label className="form-label" htmlFor="cu-last">Last name</label><input id="cu-last" className="form-control" required value={form.lastName} onChange={set('lastName')} /></div>
                                <div className="col-12"><label className="form-label" htmlFor="cu-email">Email</label><input id="cu-email" type="email" className="form-control" required value={form.email} onChange={set('email')} /></div>
                                <div className="col-6"><label className="form-label" htmlFor="cu-phone">Phone</label><input id="cu-phone" className="form-control" value={form.phone} onChange={set('phone')} /></div>
                                <div className="col-6"><label className="form-label" htmlFor="cu-city">City</label><input id="cu-city" className="form-control" value={form.city} onChange={set('city')} /></div>
                            </div>
                            <button type="submit" className="btn btn-primary w-100 mt-3" disabled={busy}>{busy ? 'Saving…' : 'Save customer'}</button>
                        </div>
                    </form>
                </div>
                <div className="col-12 col-xl-8">
                    <div className="cb-card">
                        <div className="cb-card-head">
                            <h2>All customers {customers && <span className="cb-pill muted ms-2">{customers.length}</span>}</h2>
                            <input className="form-control form-control-sm" style={{ maxWidth: 220 }} placeholder="Filter" aria-label="Filter customers"
                                value={query} onChange={(e) => setQuery(e.target.value)} />
                        </div>
                        {loading && <Loading />}
                        {error && <ErrorBox message={error} />}
                        {customers && shown.length === 0 && <div className="cb-empty"><UsersRound size={32} className="mb-2" /><div>No customers found.</div></div>}
                        {shown.length > 0 && (
                            <div className="table-responsive">
                                <table className="table cb-table">
                                    <thead><tr><th>ID</th><th>Name</th><th>Contact</th><th>City</th><th>Since</th></tr></thead>
                                    <tbody>
                                        {shown.map((c) => (
                                            <tr key={c.id}>
                                                <td className="text-muted-cb">#{c.id}</td>
                                                <td className="fw-semibold">{c.firstName} {c.lastName}</td>
                                                <td><div>{c.email}</div><div className="text-muted-cb small">{c.phone || '-'}</div></td>
                                                <td>{c.city || '-'}</td>
                                                <td className="text-muted-cb small">{formatDate(c.createdAt)}</td>
                                            </tr>
                                        ))}
                                    </tbody>
                                </table>
                            </div>
                        )}
                    </div>
                </div>
            </div>
        </>
    );
};

export default Customers;
