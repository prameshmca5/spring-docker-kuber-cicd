import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Transfers from './Transfers';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Transfers />, { path: '/t', auth: { user } });

const fill = async (ue, { to = 'CB0000000009', amount = '2500', note = 'Rent' } = {}) => {
    await ue.type(screen.getByLabelText('To account number'), to);
    await ue.clear(screen.getByLabelText('Amount (₹)'));
    await ue.type(screen.getByLabelText('Amount (₹)'), amount);
    if (note) await ue.type(screen.getByLabelText('Remarks (optional)'), note);
    await ue.click(screen.getByRole('button', { name: 'Continue' }));
};

describe('Transfers', () => {
    it('reviews, sends and shows a receipt, then starts again', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        const transfer = vi.spyOn(BankingService, 'transfer').mockResolvedValue({ ...accounts[0], balance: 49500 });
        renderPage();
        const ue = userEvent.setup();
        await screen.findByLabelText('From account');
        await fill(ue);

        expect(screen.getByText('₹2,500.00')).toBeInTheDocument();
        await ue.click(screen.getByRole('button', { name: 'Edit' }));
        await ue.click(screen.getByRole('button', { name: 'Continue' }));
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));

        expect(transfer).toHaveBeenCalledWith({ fromAccountId: 1, toAccountNumber: 'CB0000000009', amount: 2500, description: 'Rent' });
        expect(await screen.findByText('₹2,500.00 sent')).toBeInTheDocument();
        expect(screen.getByText(/New balance ₹49,500.00/)).toBeInTheDocument();
        await ue.click(screen.getByRole('button', { name: 'Make another transfer' }));
        expect(screen.getByLabelText('To account number')).toHaveValue('');
    });

    it('sends from the chosen account without remarks', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        const transfer = vi.spyOn(BankingService, 'transfer').mockResolvedValue(accounts[1]);
        renderPage();
        const ue = userEvent.setup();
        await ue.selectOptions(await screen.findByLabelText('From account'), '2');
        await fill(ue, { amount: '100', note: '' });
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));
        expect(transfer).toHaveBeenCalledWith({ fromAccountId: 2, toAccountNumber: 'CB0000000009', amount: 100, description: null });
    });

    it('blocks an amount above the balance before sending', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        const transfer = vi.spyOn(BankingService, 'transfer');
        renderPage();
        const ue = userEvent.setup();
        await screen.findByLabelText('From account');
        await fill(ue, { amount: '99999' });
        expect(screen.getByRole('alert')).toHaveTextContent('more than the available balance (₹52,000.00)');
        expect(transfer).not.toHaveBeenCalled();
    });

    it('shows the server\'s reason when a transfer fails', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        vi.spyOn(BankingService, 'transfer').mockRejectedValue({ response: { data: { message: 'No account with number CB0000000009' } } });
        renderPage();
        const ue = userEvent.setup();
        await screen.findByLabelText('From account');
        await fill(ue);
        await ue.click(screen.getByRole('button', { name: /Confirm and send/ }));
        expect(await screen.findByRole('alert')).toHaveTextContent('No account with number CB0000000009');
        expect(screen.getByRole('button', { name: 'Continue' })).toBeInTheDocument();
    });

    it('asks to open an account first, and shows load errors', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValueOnce([]).mockRejectedValueOnce(new Error('x'));
        const { unmount } = renderPage();
        expect(await screen.findByText(/You need an account to send money/)).toBeInTheDocument();
        unmount();
        renderPage();
        expect(await screen.findByRole('alert')).toBeInTheDocument();
    });
});
