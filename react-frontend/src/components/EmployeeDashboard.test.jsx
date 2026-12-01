import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import EmployeeDashboard from './EmployeeDashboard';
import EmployeeService from '../services/EmployeeService';

const alice = { id: 1, firstName: 'Alice', lastName: 'Smith', email: 'alice@example.com', department: 'Ops' };
const bob = { id: 2, firstName: 'Bob', lastName: 'Jones', email: 'bob@example.com', department: 'Dev' };
const listOf = (...emps) => ({ data: { data: emps } });

describe('EmployeeDashboard', () => {
    beforeEach(() => { vi.spyOn(console, 'error').mockImplementation(() => {}); });

    it('lists employees from the API', async () => {
        vi.spyOn(EmployeeService, 'getAllEmployees').mockResolvedValue(listOf(alice, bob));
        render(<EmployeeDashboard />);
        expect(screen.getByText('Loading directory...')).toBeInTheDocument();
        expect(await screen.findByText('Alice Smith')).toBeInTheDocument();
        expect(screen.getByText('Bob Jones')).toBeInTheDocument();
        expect(screen.getByText('Current Team (2)')).toBeInTheDocument();
        expect(screen.getByText('AS')).toBeInTheDocument();
    });

    it('shows an empty state', async () => {
        vi.spyOn(EmployeeService, 'getAllEmployees').mockResolvedValue(listOf());
        render(<EmployeeDashboard />);
        expect(await screen.findByText('No employees found')).toBeInTheDocument();
    });

    it('shows an error when the API fails', async () => {
        vi.spyOn(EmployeeService, 'getAllEmployees').mockRejectedValue(new Error('down'));
        render(<EmployeeDashboard />);
        expect(await screen.findByText(/Failed to load employee data/)).toBeInTheDocument();
    });

    it('deletes after confirmation and reloads the list', async () => {
        const getAll = vi.spyOn(EmployeeService, 'getAllEmployees')
            .mockResolvedValueOnce(listOf(alice, bob))
            .mockResolvedValueOnce(listOf(bob));
        const del = vi.spyOn(EmployeeService, 'deleteEmployee').mockResolvedValue({});
        vi.spyOn(window, 'confirm').mockReturnValue(true);
        render(<EmployeeDashboard />);

        const row = (await screen.findByText('Alice Smith')).closest('tr');
        await userEvent.click(within(row).getByTitle('Delete Employee'));

        expect(del).toHaveBeenCalledWith(1);
        expect(await screen.findByText('Current Team (1)')).toBeInTheDocument();
        expect(getAll).toHaveBeenCalledTimes(2);
    });

    it('does nothing when the delete is cancelled', async () => {
        vi.spyOn(EmployeeService, 'getAllEmployees').mockResolvedValue(listOf(alice));
        const del = vi.spyOn(EmployeeService, 'deleteEmployee');
        vi.spyOn(window, 'confirm').mockReturnValue(false);
        render(<EmployeeDashboard />);
        await userEvent.click(await screen.findByTitle('Delete Employee'));
        expect(del).not.toHaveBeenCalled();
    });

    it('alerts when the delete fails', async () => {
        vi.spyOn(EmployeeService, 'getAllEmployees').mockResolvedValue(listOf(alice));
        vi.spyOn(EmployeeService, 'deleteEmployee').mockRejectedValue(new Error('no'));
        vi.spyOn(window, 'confirm').mockReturnValue(true);
        const alert = vi.spyOn(window, 'alert').mockImplementation(() => {});
        render(<EmployeeDashboard />);
        await userEvent.click(await screen.findByTitle('Delete Employee'));
        expect(alert).toHaveBeenCalledWith('Failed to delete employee.');
    });
});
