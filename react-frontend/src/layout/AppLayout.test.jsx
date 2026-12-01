import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen, act } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route } from 'react-router-dom';
import AppLayout from './AppLayout';
import BankingService from '../services/BankingService';
import { renderWithAuth } from '../test/utils';
import { user } from '../test/fixtures';

const renderLayout = (auth = { user }) =>
    renderWithAuth(<div />, {
        path: '/dashboard', routePath: '/unused', auth,
        extraRoutes: [
            <Route key="l" path="/dashboard" element={<AppLayout />}>
                <Route index element={<div>Home page</div>} />
                <Route path="loans" element={<div>Loans page</div>} />
                <Route path="settings" element={<div>Settings page</div>} />
            </Route>,
        ],
    });

describe('AppLayout', () => {
    it('shows the grouped menu, the user and the page', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        renderLayout();
        expect(screen.getByText('Home page')).toBeInTheDocument();
        for (const g of ['Overview', 'Banking', 'Grow your money', 'Account']) expect(screen.getByText(g)).toBeInTheDocument();
        expect(screen.queryByText('Bank admin')).not.toBeInTheDocument();       // customers don't see it
        expect(screen.queryByRole('link', { name: /Customers/ })).not.toBeInTheDocument();
        expect(screen.getByRole('link', { name: /Transfers/ })).toHaveAttribute('href', '/dashboard/transfers');
        expect(screen.getByText('Offer')).toBeInTheDocument();
        expect(screen.getByText('alice')).toBeInTheDocument();
        expect(screen.getByText('Customer ID 7')).toBeInTheDocument();
        await act(async () => {});
    });

    it('loads notifications for the user, shows the count and the list', async () => {
        const get = vi.spyOn(BankingService, 'getNotifications')
            .mockResolvedValue([{ id: 1, message: '200.00 sent to CB2', timestamp: '2026-11-30T10:00:00' }]);
        renderLayout();
        expect(get).toHaveBeenCalledWith(7);
        expect(await screen.findByText('1')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Notifications' }));
        expect(screen.getByText('200.00 sent to CB2')).toBeInTheDocument();
        expect(screen.getByRole('link', { name: 'View all' })).toHaveAttribute('href', '/dashboard/notifications');
    });

    it('polls every 15 seconds, survives errors and stops on unmount', async () => {
        vi.useFakeTimers();
        try {
            vi.spyOn(console, 'error').mockImplementation(() => {});
            const get = vi.spyOn(BankingService, 'getNotifications').mockRejectedValue(new Error('down'));
            const { unmount } = renderLayout();
            await act(async () => { vi.advanceTimersByTime(15000); });
            expect(get).toHaveBeenCalledTimes(2);
            unmount();
            await act(async () => { vi.advanceTimersByTime(30000); });
            expect(get).toHaveBeenCalledTimes(2);
        } finally {
            vi.useRealTimers();
        }
    });

    it('shows an empty notification panel and skips loading without a user', async () => {
        const get = vi.spyOn(BankingService, 'getNotifications');
        renderLayout({ user: null });
        expect(get).not.toHaveBeenCalled();
        expect(screen.getByText('Guest')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Notifications' }));
        expect(screen.getByText('No new notifications')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Notifications' }));
        expect(screen.queryByText('No new notifications')).not.toBeInTheDocument();
    });

    it('searches the menu and navigates, closing the results', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        renderLayout();
        const ue = userEvent.setup();
        await ue.type(screen.getByRole('textbox', { name: 'Search' }), 'zzz');
        expect(screen.getByText(/No menu matches/)).toBeInTheDocument();
        await ue.clear(screen.getByRole('textbox', { name: 'Search' }));
        await ue.type(screen.getByRole('textbox', { name: 'Search' }), 'loa');
        await ue.click(screen.getAllByRole('link', { name: 'Loans' }).at(-1));
        expect(screen.getByText('Loans page')).toBeInTheDocument();
        expect(screen.getByRole('textbox', { name: 'Search' })).toHaveValue('');
    });

    it('opens and closes the mobile menu', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        const { container } = renderLayout();
        await userEvent.click(screen.getByRole('button', { name: 'Open menu' }));
        expect(container.querySelector('.cb-shell')).toHaveClass('menu-open');
        await userEvent.click(screen.getByRole('button', { name: 'Close menu' }));
        expect(container.querySelector('.cb-shell')).not.toHaveClass('menu-open');
    });

    it('signs out after confirming, or cancels', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        const logout = vi.fn();
        renderLayout({ user, logout });
        const ue = userEvent.setup();

        await ue.click(screen.getByRole('button', { name: 'Profile menu' }));
        await ue.click(screen.getByRole('button', { name: /sign out/i }));
        await ue.click(screen.getByRole('button', { name: 'Cancel' }));
        expect(screen.queryByText('Ready to Leave?')).not.toBeInTheDocument();

        await ue.click(screen.getByRole('button', { name: 'Profile menu' }));
        await ue.click(screen.getByRole('button', { name: /sign out/i }));
        await ue.click(screen.getByRole('button', { name: 'Yes, Log Out' }));
        expect(logout).toHaveBeenCalled();
        expect(screen.getByText('Page: /login')).toBeInTheDocument();
    });

    it('goes to settings from the profile menu', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        renderLayout();
        await userEvent.click(screen.getByRole('button', { name: 'Profile menu' }));
        await userEvent.click(screen.getAllByRole('link', { name: /Profile & Settings/ }).at(-1));
        expect(screen.getByText('Settings page')).toBeInTheDocument();
    });

    it('shows the Bank admin menu to admins', async () => {
        vi.spyOn(BankingService, 'getNotifications').mockResolvedValue([]);
        renderLayout({ user: { username: 'bankadmin', userId: 1, role: 'ROLE_ADMIN' } });
        expect(screen.getAllByText('Bank admin').length).toBe(2);              // menu group + profile label
        expect(screen.getByRole('link', { name: /Customers/ })).toHaveAttribute('href', '/dashboard/customers');
        expect(screen.getByRole('link', { name: /Employees/ })).toBeInTheDocument();
        await act(async () => {});
    });
});
