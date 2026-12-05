import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Transfers from './Transfers';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Transfers />, { path: '/t', auth: { user } });
const history = [
    { id: 2, kind: 'TRANSFER', status: 'BLOCKED', toAccountNumber: 'CB0000000009', amount: 60000, description: 'Car',
      reasons: ['A first transfer to a new payee is limited to ₹50,000'], createdAt: '2026-12-01T10:00:00' },
    { id: 1, kind: 'DEPOSIT', status: 'COMPLETED', toAccountNumber: 'CB0000000001', amount: 52000, description: null,
      reasons: [], createdAt: '2026-11-01T10:00:00' },
];

const fill = async (ue, { to = 'CB0000000009', amount = '2500', note = 'Rent' } = {}) => {
    await ue.type(screen.getByLabelText('To account number'), to);
    await ue.clear(screen.getByLabelText('Amount (₹)'));
    await ue.type(screen.getByLabelText('Amount (₹)'), amount);
    if (note) await ue.type(screen.getByLabelText('Remarks (optional)'), note);
    await ue.click(screen.getByRole('button', { name: 'Continue' }));
};

const mockLoad = (h = history) => {
    vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
    return vi.spyOn(BankingService, 'getTransferHistory').mockResolvedValue(h);
};

describe('Transfers', () => {
    it('shows limits and the history with blocked attempts and their reasons', async () => {
        mockLoad();
        renderPage();
        expect(await screen.findByText('Limits for this savings account')).toBeInTheDocument();
        expect(screen.getByText(/Per transfer ₹1,00,000 · per day ₹2,00,000/)).toBeInTheDocument();
        expect(screen.getByText('To CB0000000009')).toBeInTheDocument();
        expect(screen.getByText('A first transfer to a new payee is limited to ₹50,000')).toBeInTheDocument();
        expect(screen.getByText('Blocked')).toBeInTheDocument();
        expect(screen.getByText('Deposit')).toBeInTheDocument();
        expect(screen.getByText('Blocked transfers moved no money.')).toBeInTheDocument();
    });

    it('sends with one idempotency key per confirmed transfer and shows a receipt', async () => {
        const load = mockLoad([]);
        const transfer = vi.spyOn(BankingService, 'transfer').mockResolvedValue({ ...accounts[0], balance: 49500 });
        renderPage();
        const ue = userEvent.setup();
        expect(await screen.findByText('No transfers yet.')).toBeInTheDocument();
        await fill(ue);

        expect(screen.getByText('₹2,500.00')).toBeInTheDocument();
        await ue.click(screen.getByRole('button', { name: 'Edit' }));
        await ue.click(screen.getByRole('button', { name: 'Continue' }));
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));

        expect(transfer).toHaveBeenCalledWith({ fromAccountId: 1, toAccountNumber: 'CB0000000009', amount: 2500, description: 'Rent' },
            expect.stringMatching(/.{8,}/));
        expect(await screen.findByText('₹2,500.00 sent')).toBeInTheDocument();
        expect(screen.getByText(/New balance ₹49,500.00/)).toBeInTheDocument();
        expect(load).toHaveBeenCalledTimes(2);
        await ue.click(screen.getByRole('button', { name: 'Make another transfer' }));
        expect(screen.getByLabelText('To account number')).toHaveValue('');
    });

    it('uses the chosen account, shows its limits, and sends no remarks', async () => {
        mockLoad([]);
        const transfer = vi.spyOn(BankingService, 'transfer').mockResolvedValue(accounts[1]);
        renderPage();
        const ue = userEvent.setup();
        await ue.selectOptions(await screen.findByLabelText('From account'), '2');
        expect(screen.getByText('Limits for this current account')).toBeInTheDocument();
        await fill(ue, { amount: '100', note: '' });
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));
        expect(transfer).toHaveBeenCalledWith({ fromAccountId: 2, toAccountNumber: 'CB0000000009', amount: 100, description: null }, expect.any(String));
    });

    it('blocks an amount above the balance before sending', async () => {
        mockLoad([]);
        const transfer = vi.spyOn(BankingService, 'transfer');
        renderPage();
        const ue = userEvent.setup();
        await screen.findByLabelText('From account');
        await fill(ue, { amount: '99999' });
        expect(screen.getByRole('alert')).toHaveTextContent('more than the available balance (₹52,000.00)');
        expect(transfer).not.toHaveBeenCalled();
    });

    it('lists the bank\'s reasons when a transfer is blocked, and reloads the history', async () => {
        const load = mockLoad([]);
        vi.spyOn(BankingService, 'transfer').mockRejectedValue({ response: { status: 422, data: {
            message: 'Transfer blocked', details: ['Daily limit of ₹2,00,000 would be exceeded', 'Unusually large compared with your recent transfers'] } } });
        renderPage();
        const ue = userEvent.setup();
        await screen.findByLabelText('From account');
        await fill(ue);
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));
        const alert = await screen.findByRole('alert');
        expect(alert).toHaveTextContent('Transfer blocked');
        expect(alert).toHaveTextContent('Daily limit of ₹2,00,000 would be exceeded');
        expect(alert).toHaveTextContent('Unusually large');
        expect(load).toHaveBeenCalledTimes(2);
    });

    it('shows other failures without reloading', async () => {
        const load = mockLoad([]);
        vi.spyOn(BankingService, 'transfer').mockRejectedValue({ response: { status: 404, data: { message: 'No account with number CB0000000009' } } });
        renderPage();
        const ue = userEvent.setup();
        await screen.findByLabelText('From account');
        await fill(ue);
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));
        expect(await screen.findByRole('alert')).toHaveTextContent('No account with number CB0000000009');
        expect(load).toHaveBeenCalledTimes(1);
    });

    it('asks to open an account first, and shows load errors', async () => {
        vi.spyOn(BankingService, 'getTransferHistory').mockResolvedValue([]);
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValueOnce([]).mockRejectedValueOnce(new Error('x'));
        const { unmount } = renderPage();
        expect(await screen.findByText(/You need an account to send money/)).toBeInTheDocument();
        unmount();
        renderPage();
        expect(await screen.findByRole('alert')).toBeInTheDocument();
    });
});
