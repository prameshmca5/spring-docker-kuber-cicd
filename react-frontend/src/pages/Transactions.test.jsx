import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Transactions from './Transactions';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts, transactions } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Transactions />, { path: '/t', auth: { user } });

describe('Transactions', () => {
    it('filters by account, type and text', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        vi.spyOn(BankingService, 'getTransactions').mockResolvedValue(transactions);
        renderPage();
        expect(await screen.findByText('3 transactions')).toBeInTheDocument();
        const ue = userEvent.setup();

        await ue.selectOptions(screen.getByRole('combobox', { name: 'Account' }), '2');
        expect(screen.getByText('1 transactions')).toBeInTheDocument();
        expect(screen.getByText('Salary')).toBeInTheDocument();

        await ue.selectOptions(screen.getByRole('combobox', { name: 'Account' }), 'all');
        await ue.selectOptions(screen.getByRole('combobox', { name: 'Type' }), 'DEBIT');
        expect(screen.getByText('2 transactions')).toBeInTheDocument();
        expect(screen.getByText('Out ₹2,999.00')).toBeInTheDocument();

        await ue.type(screen.getByRole('textbox', { name: 'Search description' }), 'rent');
        expect(screen.getByText('1 transactions')).toBeInTheDocument();

        await ue.type(screen.getByRole('textbox', { name: 'Search description' }), 'zzz');
        expect(screen.getByText('No transactions match.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Download CSV/ })).toBeDisabled();
    });

    it('downloads the statement as CSV', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        vi.spyOn(BankingService, 'getTransactions').mockResolvedValue(transactions);
        URL.createObjectURL = vi.fn(() => 'blob:x');
        URL.revokeObjectURL = vi.fn();
        const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
        renderPage();
        await userEvent.click(await screen.findByRole('button', { name: /Download CSV/ }));
        expect(URL.createObjectURL).toHaveBeenCalled();
        expect(click).toHaveBeenCalled();
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:x');
    });

    it('shows a load error', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockRejectedValue(new Error('x'));
        renderPage();
        expect(await screen.findByRole('alert')).toBeInTheDocument();
        expect(within(document.body).queryByText(/transactions$/)).toBeNull();
    });
});
