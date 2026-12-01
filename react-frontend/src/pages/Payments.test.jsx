import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Payments from './Payments';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Payments />, { path: '/p', auth: { user } });
const payments = [
    { id: 4, accountId: 1, amount: 1200, status: 'SCHEDULED' },
    { id: 5, accountId: 99, amount: 1, status: 'SCHEDULED' },     // someone else's
    { id: 6, accountId: 2, amount: 300, status: 'COMPLETED' },
];

describe('Payments', () => {
    it('shows only this customer\'s payments, newest first', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        vi.spyOn(BankingService, 'getPayments').mockResolvedValue(payments);
        renderPage();
        const rows = await screen.findAllByText(/Payment #/);
        expect(rows.map((r) => r.textContent)).toEqual(['Payment #6', 'Payment #4']);
        expect(screen.getByText('Completed')).toBeInTheDocument();
    });

    it('schedules a bill payment for the chosen biller and account', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        vi.spyOn(BankingService, 'getPayments').mockResolvedValue([]);
        const create = vi.spyOn(BankingService, 'createPayment').mockResolvedValue({ id: 9 });
        renderPage();
        const ue = userEvent.setup();
        expect(await screen.findByText('No bill payments yet.')).toBeInTheDocument();
        await ue.click(screen.getByRole('link', { name: 'Mobile Recharge' }));
        await ue.selectOptions(screen.getByLabelText('Pay from'), '2');
        await ue.type(screen.getByLabelText('Amount (₹)'), '399');
        await ue.click(screen.getByRole('button', { name: 'Pay Mobile Recharge' }));
        expect(create).toHaveBeenCalledWith({ accountId: 2, amount: 399, status: 'SCHEDULED' });
        expect(await screen.findByRole('alert')).toHaveTextContent('Mobile Recharge payment of ₹399.00 scheduled from CB0000000002.');
    });

    it('reports a failed payment', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        vi.spyOn(BankingService, 'getPayments').mockResolvedValue([]);
        vi.spyOn(BankingService, 'createPayment').mockRejectedValue(new Error('x'));
        renderPage();
        const ue = userEvent.setup();
        await ue.type(await screen.findByLabelText('Amount (₹)'), '10');
        await ue.click(screen.getByRole('button', { name: 'Pay Electricity' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('could not be scheduled');
    });

    it('needs an account, and shows load errors', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValueOnce([]).mockRejectedValueOnce(new Error('x'));
        vi.spyOn(BankingService, 'getPayments').mockResolvedValue([]);
        const { unmount } = renderPage();
        expect(await screen.findByText('Open an account to pay bills.')).toBeInTheDocument();
        unmount();
        renderPage();
        expect(await screen.findByRole('alert')).toBeInTheDocument();
    });
});
