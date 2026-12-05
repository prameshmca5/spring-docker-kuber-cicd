import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from './App';
import LandingPage from './components/LandingPage';
import BankingService from './services/BankingService';
import { makeToken } from './test/utils';

describe('App routing', () => {
    it('shows the landing page at /', () => {
        window.history.pushState({}, '', '/');
        render(<App />);
        expect(screen.getByText('Banking that moves at the speed of you')).toBeInTheDocument();
    });

    it('sends unknown paths to the landing page', () => {
        window.history.pushState({}, '', '/nowhere');
        render(<App />);
        expect(screen.getByText('Everything your money needs')).toBeInTheDocument();
    });

    it('sends a logged-out visitor from /dashboard to the login page', () => {
        window.history.pushState({}, '', '/dashboard');
        render(<App />);
        expect(screen.getByText('Welcome Back')).toBeInTheDocument();
    });

    it('shows the banking dashboard to a logged-in user', async () => {
        localStorage.setItem('token', makeToken({ sub: 'alice', userId: 7, role: 'USER' }));
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue([]);
        vi.spyOn(BankingService, 'getTransactions').mockResolvedValue([]);
        window.history.pushState({}, '', '/dashboard');
        render(<App />);
        expect(await screen.findByText('Open your first account')).toBeInTheDocument();
        expect(screen.getByRole('navigation')).toHaveTextContent('Investments');
    });

    it('redirects an unknown dashboard page to the dashboard', async () => {
        localStorage.setItem('token', makeToken({ sub: 'alice', userId: 7, role: 'USER' }));
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        vi.spyOn(BankingService, 'getAccounts').mockResolvedValue([]);
        vi.spyOn(BankingService, 'getTransactions').mockResolvedValue([]);
        window.history.pushState({}, '', '/dashboard/nope');
        render(<App />);
        expect(await screen.findByText('Open your first account')).toBeInTheDocument();
    });
});

describe('LandingPage', () => {
    it('lists the bank products', () => {
        render(<MemoryRouter><LandingPage /></MemoryRouter>);
        for (const p of ['Savings & Current', 'Cards', 'Deposits', 'Loans', 'Investments', 'Bill Payments']) {
            expect(screen.getByRole('heading', { name: p })).toBeInTheDocument();
        }
    });
});
