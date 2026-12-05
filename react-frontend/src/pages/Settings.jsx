import React, { useContext, useState } from 'react';
import { User, ShieldCheck, BellRing } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import PageHeader from '../layout/PageHeader';

const PREFS = [
    { key: 'sms', label: 'SMS alerts for every transaction' },
    { key: 'email', label: 'Monthly e-statement by email' },
    { key: 'marketing', label: 'Offers and product updates' },
];

const Settings = () => {
    const { user } = useContext(AuthContext);
    const [prefs, setPrefs] = useState({ sms: true, email: true, marketing: false });
    const [saved, setSaved] = useState(false);

    const save = (e) => {
        e.preventDefault();
        setSaved(true);
    };

    return (
        <>
            <PageHeader title="Profile & Settings" subtitle="Your details, security and alert preferences" />
            <div className="row g-4">
                <div className="col-12 col-lg-5">
                    <div className="cb-card">
                        <div className="cb-card-head"><h2><User size={17} className="me-2" />Profile</h2></div>
                        <div className="cb-card-body">
                            <div className="d-flex align-items-center gap-3 mb-4">
                                <span className="cb-avatar" style={{ width: 56, height: 56, fontSize: '1.3rem' }}>{(user?.username || '?').charAt(0).toUpperCase()}</span>
                                <div><div className="fw-bold fs-5">{user?.username || '-'}</div><div className="text-muted-cb small">Customer ID {user?.userId ?? '-'}</div></div>
                            </div>
                            <dl className="row mb-0">
                                <dt className="col-5 text-muted-cb fw-normal">Username</dt><dd className="col-7">{user?.username || '-'}</dd>
                                <dt className="col-5 text-muted-cb fw-normal">Role</dt><dd className="col-7">{(user?.role || '-').replace('ROLE_', '')}</dd>
                                <dt className="col-5 text-muted-cb fw-normal">Customer ID</dt><dd className="col-7">{user?.userId ?? '-'}</dd>
                            </dl>
                        </div>
                    </div>
                    <div className="cb-card mt-4">
                        <div className="cb-card-head"><h2><ShieldCheck size={17} className="me-2" />Security</h2></div>
                        <div className="cb-card-body small">
                            <p className="mb-2">You're signed in with a secure token over HTTPS. It expires automatically after 24 hours.</p>
                            <p className="mb-0 text-muted-cb">Never share your password or one-time codes. CloudBank will never ask for them.</p>
                        </div>
                    </div>
                </div>
                <div className="col-12 col-lg-7">
                    <form className="cb-card" onSubmit={save} aria-label="Alert preferences">
                        <div className="cb-card-head"><h2><BellRing size={17} className="me-2" />Alerts and communication</h2></div>
                        <div className="cb-card-body">
                            {saved && <div className="alert alert-success" role="alert">Preferences saved.</div>}
                            {PREFS.map((p) => (
                                <div key={p.key} className="form-check form-switch mb-3">
                                    <input className="form-check-input" type="checkbox" id={`pref-${p.key}`} checked={prefs[p.key]}
                                        onChange={() => { setSaved(false); setPrefs({ ...prefs, [p.key]: !prefs[p.key] }); }} />
                                    <label className="form-check-label" htmlFor={`pref-${p.key}`}>{p.label}</label>
                                </div>
                            ))}
                            <button type="submit" className="btn btn-primary">Save preferences</button>
                        </div>
                    </form>
                </div>
            </div>
        </>
    );
};

export default Settings;
