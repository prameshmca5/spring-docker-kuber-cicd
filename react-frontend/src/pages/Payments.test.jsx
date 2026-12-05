import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Payments from './Payments';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user, accounts } from '../test/fixtures';

const renderPage = () => renderWithAuth(<Payments />, { path: '/p', auth: { user } });
const payments = [
    { id: 6, accountId: 2, amount: 300, status: 'PAID', billerName: 'Broadband', paidAt: '2026-12-01T10:00:00', dueDate: '2026-12-01' },
    { id: 5, accountId: 1, amount: 99999, status: 'FAILED', billerName: 'Insurance', failureReason: 'Insufficient funds', dueDate: '2026-12-01' },
    { id: 4, accountId: 1, amount: 1200, status: 'SCHEDULED', billerName: 'Electricity', dueDate: '2026-12-20' },
    { id: 3, accountId: 1, amount: 5, status: 'CANCELLED', billerName: null, dueDate: null },
];
const load = (p = payments) => {
    vi.spyOn(BankingService, 'getAccounts').mockResolvedValue(accounts);
    return vi.spyOn(BankingService, 'getPayments').mockResolvedValue(p);
};

describe('Payments', () => {
    it('shows each payment with its status, failure reason and due or paid date', async () => {
        load();
        renderPage();
        const table = await screen.findByRole('table', { name: 'Your payments' });
        expect(within(table).getByText('Broadband')).toBeInTheDocument();
        expect(screen.getByText('Paid')).toBeInTheDocument();
        expect(screen.getByText('Insufficient funds')).toBeInTheDocument();
        expect(screen.getByText('Scheduled')).toBeInTheDocument();
        expect(screen.getByText('Cancelled')).toBeInTheDocument();
        expect(screen.getByText('Payment #3')).toBeInTheDocument();
        expect(screen.getByText(/due 20 Dec 2026/)).toBeInTheDocument();
        expect(screen.getByText(/paid 01 Dec 2026/)).toBeInTheDocument();
        expect(screen.getAllByRole('button', { name: /Cancel payment/ })).toHaveLength(1);   // only scheduled ones
    });

    it('schedules a bill for the chosen biller, account and date', async () => {
        const get = load([]);
        const create = vi.spyOn(BankingService, 'createPayment').mockResolvedValue({ id: 9 });
        renderPage();
        const ue = userEvent.setup();
        expect(await screen.findByText('No bill payments yet.')).toBeInTheDocument();
        await ue.click(screen.getByRole('link', { name: 'Mobile Recharge' }));
        await ue.selectOptions(screen.getByLabelText('Pay from'), '2');
        await ue.type(screen.getByLabelText('Amount (₹)'), '399');
        await ue.click(screen.getByRole('button', { name: 'Pay Mobile Recharge' }));
        expect(create).toHaveBeenCalledWith({ accountId: 2, amount: 399, billerId: 'mobile', billerName: 'Mobile Recharge',
            dueDate: new Date().toLocaleDateString('en-CA') });
        expect(await screen.findByRole('alert')).toHaveTextContent('Mobile Recharge payment of ₹399.00 from CB0000000002 will be paid today.');
        expect(get).toHaveBeenCalledTimes(2);

        await ue.clear(screen.getByLabelText('Pay on'));
        await ue.type(screen.getByLabelText('Pay on'), '2099-01-15');
        await ue.type(screen.getByLabelText('Amount (₹)'), '10');
        await ue.click(screen.getByRole('button', { name: 'Pay Mobile Recharge' }));
        expect(await screen.findByText(/will be paid on 15 Jan 2099/)).toBeInTheDocument();
    });

    it('cancels a scheduled payment, and reports failures', async () => {
        const get = load();
        const cancel = vi.spyOn(BankingService, 'cancelPayment').mockResolvedValueOnce({}).mockRejectedValueOnce(
            { response: { data: { message: 'Only scheduled payments can be cancelled (this one is PAID)' } } });
        renderPage();
        const ue = userEvent.setup();
        await ue.click(await screen.findByRole('button', { name: 'Cancel payment 4' }));
        expect(cancel).toHaveBeenCalledWith(4);
        expect(await screen.findByRole('alert')).toHaveTextContent('Payment #4 cancelled.');
        expect(get).toHaveBeenCalledTimes(2);
        await ue.click(await screen.findByRole('button', { name: 'Cancel payment 4' }));
        expect(await screen.findByText(/Only scheduled payments can be cancelled/)).toBeInTheDocument();
    });

    it('reports a payment that could not be scheduled', async () => {
        load([]);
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

    it('shows saga states in plain words and each payment\'s steps', async () => {
        load([
            { id: 11, accountId: 1, amount: 6000, status: 'REFUNDED', billerName: 'Mobile Recharge', dueDate: '2026-12-01',
              failureReason: 'Biller rejected the payment: The biller accepts at most 5000 per payment' },
            { id: 12, accountId: 1, amount: 100, status: 'DEBITED', billerName: 'Piped Gas', dueDate: '2026-12-01' },
            { id: 13, accountId: 1, amount: 100, status: 'REFUND_PENDING', billerName: 'Water', dueDate: '2026-12-01' },
        ]);
        const steps = vi.spyOn(BankingService, 'getPaymentSteps').mockResolvedValueOnce([
            { id: 1, step: 'DEBIT', outcome: 'DONE', detail: 'Debited 6000 (payment-11)', at: '2026-12-01T10:00:00' },
            { id: 2, step: 'SETTLE', outcome: 'REJECTED', detail: 'Biller rejected the payment', at: '2026-12-01T10:00:01' },
            { id: 3, step: 'REFUND', outcome: 'DONE', detail: 'Refunded 6000 (refund-payment-11)', at: '2026-12-01T10:00:02' },
        ]).mockRejectedValueOnce(new Error('x'));
        renderPage();
        const ue = userEvent.setup();
        expect(await screen.findByText('Refunded')).toBeInTheDocument();
        expect(screen.getByText('Processing')).toBeInTheDocument();
        expect(screen.getByText('Refunding')).toBeInTheDocument();
        expect(screen.getByText(/at most 5000 per payment · amount refunded/)).toBeInTheDocument();

        await ue.click(screen.getByRole('button', { name: 'Steps of payment 11' }));
        const saga = await screen.findByRole('list', { name: 'Saga of payment 11' });
        expect(saga).toHaveTextContent('Debit account');
        expect(saga).toHaveTextContent('Pay biller');
        expect(saga).toHaveTextContent('Rejected');
        expect(saga).toHaveTextContent('Refund (compensation)');
        expect(steps).toHaveBeenCalledWith(11);
        await ue.click(screen.getByRole('button', { name: 'Steps of payment 11' }));
        expect(screen.queryByRole('list', { name: 'Saga of payment 11' })).not.toBeInTheDocument();

        await ue.click(screen.getByRole('button', { name: 'Steps of payment 12' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Could not load the payment steps.');
    });
});
