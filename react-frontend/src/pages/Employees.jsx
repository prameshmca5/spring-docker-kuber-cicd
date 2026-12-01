import React from 'react';
import PageHeader from '../layout/PageHeader';
import EmployeeDashboard from '../components/EmployeeDashboard';

const Employees = () => (
    <>
        <PageHeader title="Employees" subtitle="Bank staff directory (employee-service)" />
        <EmployeeDashboard />
    </>
);

export default Employees;
