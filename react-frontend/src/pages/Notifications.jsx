import React, { useContext } from 'react';
import { Bell } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import useAsync from '../hooks/useAsync';
import PageHeader from '../layout/PageHeader';
import { Loading, ErrorBox } from '../layout/Status';
import { formatDate } from '../utils/format';

const Notifications = () => {
    const { user } = useContext(AuthContext);
    const { loading, error, data, reload } = useAsync(() => BankingService.getNotifications(user?.userId), String(user?.userId));

    return (
        <>
            <PageHeader title="Notifications" subtitle="Alerts about your accounts, transfers and payments"
                actions={<button type="button" className="btn btn-light border" onClick={reload}>Refresh</button>} />
            <div className="cb-card">
                {loading && <Loading />}
                {error && <ErrorBox message={error} />}
                {data && data.length === 0 && <div className="cb-empty"><Bell size={32} className="mb-2" /><div>You're all caught up.</div></div>}
                {data && data.map((n) => (
                    <div key={n.id ?? `${n.timestamp}-${n.message}`} className="d-flex gap-3 align-items-start p-3 border-bottom">
                        <span className="cb-stat-icon"><Bell size={18} /></span>
                        <div>
                            <div className="fw-medium">{n.message}</div>
                            <div className="text-muted-cb small">{formatDate(n.timestamp, true)}</div>
                        </div>
                    </div>
                ))}
            </div>
        </>
    );
};

export default Notifications;
