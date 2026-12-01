import React from 'react';
import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import Cards from './Cards';
import Deposits from './Deposits';
import Loans from './Loans';
import Investments from './Investments';
import Support from './Support';

const show = (ui) => render(<MemoryRouter>{ui}</MemoryRouter>);

describe('Cards', () => {
    it('freezes a card and turns off online payments', async () => {
        show(<Cards />);
        expect(screen.getByText('Demo data')).toBeInTheDocument();
        expect(screen.getByText('Platinum Debit')).toBeInTheDocument();
        expect(screen.getAllByText(/Minimum due/)).toHaveLength(2);           // credit cards only
        await userEvent.click(screen.getAllByLabelText(/Freeze card/)[0]);
        expect(screen.getByTestId('card-c1')).toHaveClass('frozen');
        expect(screen.getByText(/Card frozen/)).toBeInTheDocument();
        const online = screen.getAllByLabelText(/Online payments/)[0];
        expect(online).toBeChecked();
        await userEvent.click(online);
        expect(online).not.toBeChecked();
    });
});

describe('Deposits', () => {
    it('lists deposits and calculates FD maturity', async () => {
        show(<Deposits />);
        expect(screen.getByText('Recurring Deposit')).toBeInTheDocument();
        expect(screen.getByText('/month')).toBeInTheDocument();
        expect(screen.getByTestId('fd-maturity')).toHaveTextContent('₹1,15,114'); // 1,00,000 @7.1% for 24 months, quarterly
        const amount = screen.getByLabelText('Deposit amount (₹)');
        await userEvent.clear(amount);
        expect(screen.getByTestId('fd-maturity')).toHaveTextContent('₹0.00');
        await userEvent.type(amount, '50000');
        await userEvent.clear(screen.getByLabelText('Tenure (months)'));
        await userEvent.type(screen.getByLabelText('Tenure (months)'), '12');
        await userEvent.clear(screen.getByLabelText('Rate (% p.a.)'));
        await userEvent.type(screen.getByLabelText('Rate (% p.a.)'), '0');
        expect(screen.getByTestId('fd-maturity')).toHaveTextContent('₹50,000.00');
    });
});

describe('Loans', () => {
    it('shows loans, calculates EMI and applies', async () => {
        show(<Loans />);
        expect(screen.getAllByText('Home Loan').length).toBeGreaterThan(1);
        expect(screen.getByText('34 of 240 EMIs')).toBeInTheDocument();
        expect(screen.getByTestId('emi')).toHaveTextContent('₹16,251');      // 5,00,000 @10.5% for 36 months
        await userEvent.selectOptions(screen.getByLabelText('Loan type'), 'Car Loan');
        expect(screen.getByLabelText('Rate (%)')).toHaveValue(9.1);
        await userEvent.clear(screen.getByLabelText('Rate (%)'));
        await userEvent.type(screen.getByLabelText('Rate (%)'), '0');
        expect(screen.getByTestId('emi')).toHaveTextContent('₹13,888.89');   // no interest: amount / months
        await userEvent.clear(screen.getByLabelText('Months'));
        expect(screen.getByTestId('emi')).toHaveTextContent('₹0.00');
        await userEvent.click(screen.getByRole('button', { name: 'Apply now' }));
        expect(screen.getByRole('alert')).toHaveTextContent('Application for a Car Loan of ₹5,00,000 received.');
    });
});

describe('Investments', () => {
    it('summarises the portfolio', () => {
        show(<Investments />);
        expect(screen.getByText('₹3,10,000')).toBeInTheDocument();           // invested
        expect(screen.getByText('₹3,53,960')).toBeInTheDocument();           // current
        expect(screen.getByText('(14.2%)')).toBeInTheDocument();
        expect(screen.getByText('-3.4%')).toBeInTheDocument();               // the fund in loss
        expect(screen.getAllByText('Equity').length).toBeGreaterThan(1);
    });
});

describe('Support', () => {
    it('toggles FAQs and raises a request', async () => {
        show(<Support />);
        expect(screen.getByText(/Open Transfers, pick the account/)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /Where can I see my statement/ }));
        expect(screen.getByText(/Transactions shows the history/)).toBeInTheDocument();
        expect(screen.queryByText(/Open Transfers, pick the account/)).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /Where can I see my statement/ }));
        expect(screen.queryByText(/Transactions shows the history/)).not.toBeInTheDocument();

        await userEvent.selectOptions(screen.getByLabelText('Topic'), 'Cards');
        await userEvent.type(screen.getByLabelText('How can we help?'), 'Card not delivered');
        await userEvent.click(screen.getByRole('button', { name: 'Send request' }));
        expect(screen.getByRole('alert')).toHaveTextContent(/Request SR\d{7} created/);
        expect(screen.getByLabelText('How can we help?')).toHaveValue('');
    });
});
