import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Customers from './Customers';
import Employees from './Employees';
import Notifications from './Notifications';
import Settings from './Settings';
import BankingService from '../services/BankingService';
import EmployeeService from '../services/EmployeeService';
import { renderWithAuth } from '../test/utils';
import { user } from '../test/fixtures';

const customers = [
    { id: 1, firstName: 'Ravi', lastName: 'Kumar', email: 'ravi@example.com', phone: '+91 98400 11111', city: 'Chennai', createdAt: '2026-11-01T10:00:00' },
    { id: 2, firstName: 'Meera', lastName: 'Iyer', email: 'meera@example.com', phone: null, city: null, createdAt: null },
];

describe('Customers', () => {
    it('lists and filters customers', async () => {
        vi.spyOn(BankingService, 'getCustomers').mockResolvedValue(customers);
        renderWithAuth(<Customers />, { auth: { user } });
        expect(await screen.findByText('Ravi Kumar')).toBeInTheDocument();
        expect(screen.getByText('Meera Iyer')).toBeInTheDocument();
        await userEvent.type(screen.getByRole('textbox', { name: 'Filter customers' }), 'chennai');
        expect(screen.queryByText('Meera Iyer')).not.toBeInTheDocument();
        await userEvent.type(screen.getByRole('textbox', { name: 'Filter customers' }), 'zzz');
        expect(screen.getByText('No customers found.')).toBeInTheDocument();
    });

    it('adds a customer and reports errors', async () => {
        vi.spyOn(BankingService, 'getCustomers').mockResolvedValue([]);
        const create = vi.spyOn(BankingService, 'createCustomer')
            .mockResolvedValueOnce({ id: 3, firstName: 'Anu', lastName: 'Raj' })
            .mockRejectedValueOnce({ response: { data: { message: 'A customer with this email already exists' } } });
        renderWithAuth(<Customers />, { auth: { user } });
        const ue = userEvent.setup();
        await screen.findByText('No customers found.');

        const fill = async () => {
            await ue.type(screen.getByLabelText('First name'), 'Anu');
            await ue.type(screen.getByLabelText('Last name'), 'Raj');
            await ue.type(screen.getByLabelText('Email'), 'anu@example.com');
            await ue.click(screen.getByRole('button', { name: 'Save customer' }));
        };
        await fill();
        expect(create).toHaveBeenCalledWith({ firstName: 'Anu', lastName: 'Raj', email: 'anu@example.com', phone: null, city: null });
        expect(await screen.findByRole('alert')).toHaveTextContent('Customer Anu Raj added (ID 3).');
        expect(screen.getByLabelText('First name')).toHaveValue('');

        await ue.type(screen.getByLabelText('Phone'), '+91 90000 00000');
        await ue.type(screen.getByLabelText('City'), 'Pune');
        await fill();
        expect(create).toHaveBeenLastCalledWith(expect.objectContaining({ phone: '+91 90000 00000', city: 'Pune' }));
        expect(await screen.findByText('A customer with this email already exists')).toBeInTheDocument();
    });

    it('shows a load error', async () => {
        vi.spyOn(BankingService, 'getCustomers').mockRejectedValue(new Error('x'));
        renderWithAuth(<Customers />, { auth: { user } });
        expect(await screen.findByText(/Could not load data/)).toBeInTheDocument();
    });
});

describe('Employees', () => {
    it('wraps the employee directory', async () => {
        vi.spyOn(EmployeeService, 'getAllEmployees').mockResolvedValue({ data: { data: [] } });
        renderWithAuth(<Employees />, { auth: { user } });
        expect(screen.getByRole('heading', { name: 'Employees' })).toBeInTheDocument();
        expect(await screen.findByText('No employees found')).toBeInTheDocument();
    });
});

describe('Notifications', () => {
    it('lists notifications and refreshes', async () => {
        const get = vi.spyOn(BankingService, 'getNotifications')
            .mockResolvedValueOnce([{ id: 1, message: 'Salary credited', timestamp: '2026-11-30T10:00:00' }])
            .mockResolvedValueOnce([]);
        renderWithAuth(<Notifications />, { auth: { user } });
        expect(await screen.findByText('Salary credited')).toBeInTheDocument();
        expect(get).toHaveBeenCalledWith(7);
        await userEvent.click(screen.getByRole('button', { name: 'Refresh' }));
        expect(await screen.findByText("You're all caught up.")).toBeInTheDocument();
    });

    it('shows a load error', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockRejectedValue(new Error('x'));
        renderWithAuth(<Notifications />, { auth: { user } });
        expect(await screen.findByRole('alert')).toBeInTheDocument();
    });
});

describe('Settings', () => {
    it('shows the profile and saves preferences', async () => {
        renderWithAuth(<Settings />, { auth: { user } });
        expect(screen.getAllByText('alice').length).toBeGreaterThan(0);
        expect(screen.getByText('USER')).toBeInTheDocument();
        await userEvent.click(screen.getByLabelText('Offers and product updates'));
        expect(screen.getByLabelText('Offers and product updates')).toBeChecked();
        await userEvent.click(screen.getByRole('button', { name: 'Save preferences' }));
        expect(screen.getByRole('alert')).toHaveTextContent('Preferences saved.');
        await userEvent.click(screen.getByLabelText('SMS alerts for every transaction'));
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('copes without a user', () => {
        renderWithAuth(<Settings />, { auth: { user: null } });
        expect(screen.getByText('?')).toBeInTheDocument();
    });
});
