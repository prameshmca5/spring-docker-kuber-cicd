import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import LedgerHealth from './LedgerHealth';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';

const ok = { checkedAt: '2026-12-01T10:00:00Z', accounts: 12, ledgerBalanced: true, totalDebits: 1000, totalCredits: 1000, mismatches: [], ok: true };
const bad = { ...ok, ledgerBalanced: false, ok: false, totalCredits: 990,
    mismatches: [{ accountId: 3, accountNumber: 'CB0000000003', accountBalance: 500, ledgerBalance: 490, difference: 10 }] };

describe('LedgerHealth', () => {
    it('shows a balanced ledger and runs again on request', async () => {
        const get = vi.spyOn(BankingService, 'getReconciliation').mockResolvedValueOnce(ok).mockResolvedValueOnce(bad);
        renderWithAuth(<LedgerHealth />);
        expect(await screen.findByText('In balance')).toBeInTheDocument();
        expect(screen.getByText(/12 accounts checked/)).toBeInTheDocument();
        expect(screen.getByText('Every account balance matches the ledger.')).toBeInTheDocument();
        expect(screen.getByText('Yes')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', { name: 'Run again' }));
        expect(await screen.findByText('Differences found')).toBeInTheDocument();
        expect(screen.getByText('CB0000000003')).toBeInTheDocument();
        expect(screen.getByText('₹10.00')).toBeInTheDocument();
        expect(screen.getByText('No')).toBeInTheDocument();
        expect(get).toHaveBeenCalledTimes(2);
    });

    it('shows a load error (e.g. not an admin)', async () => {
        vi.spyOn(BankingService, 'getReconciliation').mockRejectedValue({ response: { data: { message: 'Bank administrators only' } } });
        renderWithAuth(<LedgerHealth />);
        expect(await screen.findByRole('alert')).toHaveTextContent('Bank administrators only');
    });
});
