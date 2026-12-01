import React from 'react';
import { FlaskConical } from 'lucide-react';

export const Loading = ({ label = 'Loading…' }) => (
    <div className="cb-empty">
        <div className="spinner-border text-primary" role="status"><span className="visually-hidden">Loading...</span></div>
        <div className="mt-2 small">{label}</div>
    </div>
);

export const ErrorBox = ({ message }) => <div className="alert alert-danger m-3" role="alert">{message}</div>;

export const DemoBadge = () => (
    <span className="cb-demo" title="This product has no backend service yet; the figures are sample data.">
        <FlaskConical size={13} /> Demo data
    </span>
);
