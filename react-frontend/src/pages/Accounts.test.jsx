import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Accounts from './Accounts';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Accounts />, { path: '/dashboard/accounts', auth: { user } });

describe('Accounts', () => {
    it('lists the customer\'s accounts', async () => {
        const get = vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        renderPage();
        expect(await screen.findByText('CB0000000001')).toBeInTheDocument();
        expect(get).toHaveBeenCalledWith(7);
        expect(screen.getByText('₹52,000.00')).toBeInTheDocument();
        expect(screen.getByText('Current')).toBeInTheDocument();
    });

    it('copies an account number', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        const ue = userEvent.setup();
        const write = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue();
        renderPage();
        await ue.click(await screen.findByRole('button', { name: 'Copy CB0000000001' }));
        expect(write).toHaveBeenCalledWith('CB0000000001');
    });

    it('opens a new account and reloads the list', async () => {
        const get = vi.spyOn(BankingService, 'getAccounts').mockResolvedValueOnce([]).mockResolvedValueOnce(accounts);
        const open = vi.spyOn(BankingService, 'openAccount').mockResolvedValue({ accountType: 'CURRENT', accountNumber: 'CB0000000002' });
        renderPage();
        expect(await screen.findByText(/don't have an account yet/)).toBeInTheDocument();

        const ue = userEvent.setup();
        await ue.click(screen.getByRole('button', { name: /Open account/ }));
        await ue.selectOptions(screen.getByLabelText('Account type'), 'CURRENT');
        await ue.type(screen.getByLabelText('Opening deposit (₹)'), '1500');
        await ue.click(screen.getAllByRole('button', { name: 'Open account' }).at(-1));

        expect(open).toHaveBeenCalledWith({ customerId: 7, accountType: 'CURRENT', initialDeposit: 1500 });
        expect(await screen.findByText('Current account CB0000000002 is open.')).toBeInTheDocument();
        expect(get).toHaveBeenCalledTimes(2);
    });

    it('opens with no deposit, shows API errors, and can cancel the form', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        const open = vi.spyOn(BankingService, 'openAccount').mockRejectedValue({ response: { data: { message: 'customerId is required' } } });
        renderPage();
        const ue = userEvent.setup();
        await ue.click(await screen.findByRole('button', { name: /Open account/ }));
        await ue.click(screen.getAllByRole('button', { name: 'Open account' }).at(-1));
        expect(open).toHaveBeenCalledWith({ customerId: 7, accountType: 'SAVINGS', initialDeposit: 0 });
        expect(await screen.findByRole('alert')).toHaveTextContent('customerId is required');
        await ue.click(screen.getByRole('button', { name: 'Cancel' }));
        expect(screen.queryByLabelText('Account type')).not.toBeInTheDocument();
    });

    it('shows a load error', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockRejectedValue(new Error('x'));
        renderPage();
        expect(await screen.findByRole('alert')).toHaveTextContent('Could not load data');
    });
});
