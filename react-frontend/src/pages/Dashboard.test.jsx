import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import Dashboard from './Dashboard';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts, transactions } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Dashboard />, { path: '/dashboard', auth: { user } });

describe('Dashboard', () => {
    it('shows balances, this month\'s flows, recent transactions and accounts', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
        const tx = vi.spyOn(BankingService, 'getTransactions').mockResolvedValue(transactions);
        renderPage();

        expect(await screen.findByText('₹60,000.00')).toBeInTheDocument();        // 52,000 + 8,000
        expect(tx).toHaveBeenCalledWith([1, 2]);
        expect(screen.getByText('across 2 accounts')).toBeInTheDocument();
        expect(screen.getByText('₹85,000')).toBeInTheDocument();                  // money in this month
        expect(screen.getByText('₹2,500')).toBeInTheDocument();                   // money out this month
        expect(screen.getByText('Transfer to CB0000000009 - Rent')).toBeInTheDocument();
        expect(screen.getByText('Debit')).toBeInTheDocument();                    // no description
        expect(screen.getAllByText('Savings').length).toBeGreaterThan(0);
        expect(screen.getByLabelText('Spending by month').children).toHaveLength(6);
        expect(screen.getByText('Pre-approved personal loan')).toBeInTheDocument();
        expect(screen.queryByText('Open your first account')).not.toBeInTheDocument();
    });

    it('invites a new customer to open an account', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue([{ ...accounts[0], balance: 0 }].slice(0, 0));
        vi.spyOn(BankingService, 'getTransactions').mockResolvedValue([]);
        renderPage();
        expect(await screen.findByText('Open your first account')).toBeInTheDocument();
        expect(screen.getByText('across 0 accounts')).toBeInTheDocument();
        expect(screen.getByText(/No transactions yet/)).toBeInTheDocument();
        expect(screen.getByText('No accounts yet.')).toBeInTheDocument();
    });

    it('says "1 account" for a single account', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue([accounts[0]]);
        vi.spyOn(BankingService, 'getTransactions').mockResolvedValue([]);
        renderPage();
        expect(await screen.findByText('across 1 account')).toBeInTheDocument();
    });

    it('shows an error when the accounts can\'t load', async () => {
        vi.spyOn(BankingService, 'getAccounts').mockRejectedValue({ response: { data: { message: 'account-service down' } } });
        renderPage();
        expect(await screen.findByRole('alert')).toHaveTextContent('account-service down');
    });
});
