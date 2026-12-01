import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from './App';
import AccountsCards from './components/AccountsCards';
import Transfers from './components/Transfers';
import Settings from './components/Settings';
import LandingPage from './components/LandingPage';
import NotificationService from './services/NotificationService';
import EmployeeService from './services/EmployeeService';
import { makeToken } from './test/utils';

describe('App routing', () => {
    it('shows the landing page at /', () => {
        window.history.pushState({}, '', '/');
        render(<App />);
        expect(document.body.textContent.length).toBeGreaterThan(0);
        expect(screen.getAllByRole('link').length).toBeGreaterThan(0);
    });

    it('sends a logged-out visitor from /dashboard to the login page', () => {
        window.history.pushState({}, '', '/dashboard');
        render(<App />);
        expect(screen.getByText('Welcome Back')).toBeInTheDocument();
    });

    it('shows the dashboard to a logged-in user', async () => {
        localStorage.setItem('token', makeToken({ sub: 'alice', userId: 7, role: 'USER' }));
        vi.spyOn(NotificationService, 'getNotifications').mockResolvedValue({ data: [] });
        vi.spyOn(EmployeeService, 'getAllEmployees').mockResolvedValue({ data: { data: [] } });
        window.history.pushState({}, '', '/dashboard');
        render(<App />);
        expect(await screen.findByText('No employees found')).toBeInTheDocument();
        expect(screen.getByText('Cloud Banking Platform')).toBeInTheDocument();
    });
});

describe('static pages render', () => {
    it.each([
        ['LandingPage', LandingPage],
        ['AccountsCards', AccountsCards],
        ['Transfers', Transfers],
        ['Settings', Settings],
    ])('%s', (name, page) => {
        const { container } = render(<MemoryRouter>{React.createElement(page)}</MemoryRouter>);
        expect(name).toBeTruthy();
        expect(container.textContent.trim().length).toBeGreaterThan(0);
    });
});
