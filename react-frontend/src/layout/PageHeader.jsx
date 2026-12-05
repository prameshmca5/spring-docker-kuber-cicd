import React from 'react';

const PageHeader = ({ title, subtitle, actions }) => (
    <div className="cb-page-head">
        <div>
            <h1>{title}</h1>
            {subtitle && <p>{subtitle}</p>}
        </div>
        {actions && <div className="d-flex flex-wrap gap-2">{actions}</div>}
    </div>
);

export default PageHeader;
