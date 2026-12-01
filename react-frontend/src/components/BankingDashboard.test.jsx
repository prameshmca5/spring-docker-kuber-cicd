import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen, act } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route } from 'react-router-dom';
import BankingDashboard from './BankingDashboard';
import NotificationService from '../services/NotificationService';
import { renderWithAuth } from '../test/utils';

const user = { username: 'alice', id: 7, userId: 7, role: 'USER' };
const renderDashboard = (auth = { user }) =>
    renderWithAuth(<div />, {
        path: '/dashboard', routePath: '/unused', auth,
        extraRoutes: [
            <Route key="d" path="/dashboard" element={<BankingDashboard />}>
                <Route index element={<div>Dashboard home</div>} />
            </Route>,
        ],
    });

describe('BankingDashboard', () => {
    it('fetches the user\'s notifications and shows them in the bell menu', async () => {
        const get = vi.spyOn(NotificationService, 'getNotifications')
            .mockResolvedValue({ data: [{ message: 'Salary credited', timestamp: '2026-11-30T10:00:00Z' }] });
        renderDashboard();

        expect(screen.getByText('Dashboard home')).toBeInTheDocument();
        expect(screen.getByText('alice')).toBeInTheDocument();
        expect(get).toHaveBeenCalledWith(7);
        expect(await screen.findByText('1')).toBeInTheDocument(); // badge

        await userEvent.click(screen.getByText('unread messages').closest('button'));
        expect(screen.getByText('Salary credited')).toBeInTheDocument();
        expect(screen.getByText('1 New')).toBeInTheDocument();
    });

    it('polls notifications every 15 seconds and stops on unmount', async () => {
        vi.useFakeTimers();
        try {
            const get = vi.spyOn(NotificationService, 'getNotifications').mockResolvedValue({ data: [] });
            const { unmount } = renderDashboard();
            expect(get).toHaveBeenCalledTimes(1);
            await act(async () => { vi.advanceTimersByTime(15000); });
            expect(get).toHaveBeenCalledTimes(2);
            unmount();
            await act(async () => { vi.advanceTimersByTime(30000); });
            expect(get).toHaveBeenCalledTimes(2);
        } finally {
            vi.useRealTimers();
        }
    });

    it('shows an empty notification menu and survives fetch errors', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.spyOn(NotificationService, 'getNotifications').mockRejectedValue(new Error('down'));
        renderDashboard();
        await act(async () => {});
        await userEvent.click(screen.getAllByRole('button')[1]); // bell (after the navbar toggler)
        expect(screen.getByText('No new notifications')).toBeInTheDocument();
    });

    it('does not fetch notifications without a logged-in user', () => {
        const get = vi.spyOn(NotificationService, 'getNotifications');
        renderDashboard({ user: null });
        expect(get).not.toHaveBeenCalled();
        expect(screen.getByText('Admin User')).toBeInTheDocument();
    });

    it('signs out after confirming in the modal', async () => {
        vi.spyOn(NotificationService, 'getNotifications').mockResolvedValue({ data: [] });
        const logout = vi.fn();
        renderDashboard({ user, logout });
        const ue = userEvent.setup();

        await ue.click(screen.getByText('alice'));
        await ue.click(screen.getByRole('button', { name: /sign out/i }));
        await ue.click(screen.getByRole('button', { name: 'Cancel' }));
        expect(screen.queryByText('Ready to Leave?')).not.toBeInTheDocument();

        await ue.click(screen.getByText('alice'));
        await ue.click(screen.getByRole('button', { name: /sign out/i }));
        await ue.click(screen.getByRole('button', { name: 'Yes, Log Out' }));
        expect(logout).toHaveBeenCalled();
        expect(screen.getByText('Page: /login')).toBeInTheDocument();
    });

    it('closes the profile menu when Settings is chosen', async () => {
        vi.spyOn(NotificationService, 'getNotifications').mockResolvedValue({ data: [] });
        renderDashboard();
        await userEvent.click(screen.getByText('alice'));
        const menuSettings = screen.getAllByRole('link', { name: /settings/i }).at(-1);
        await userEvent.click(menuSettings);
        expect(screen.queryByRole('button', { name: /sign out/i })).not.toBeInTheDocument();
    });
});
