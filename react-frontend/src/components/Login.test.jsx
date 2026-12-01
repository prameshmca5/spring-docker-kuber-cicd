import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Login from './Login';
import { renderWithAuth } from '../test/utils';

const fillAndSubmit = async () => {
    const user = userEvent.setup();
    await user.type(screen.getByPlaceholderText('Username'), 'alice');
    await user.type(screen.getByPlaceholderText('Password'), 'pw');
    await user.click(screen.getByRole('button', { name: /sign in/i }));
};

describe('Login', () => {
    it('goes to the dashboard after a successful login', async () => {
        const login = vi.fn().mockResolvedValue(true);
        renderWithAuth(<Login />, { path: '/login', auth: { login } });
        await fillAndSubmit();
        expect(login).toHaveBeenCalledWith('alice', 'pw');
        expect(await screen.findByText('Page: /dashboard')).toBeInTheDocument();
    });

    it('shows an error for wrong credentials', async () => {
        renderWithAuth(<Login />, { path: '/login', auth: { login: vi.fn().mockResolvedValue(false) } });
        await fillAndSubmit();
        expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username or password');
    });

    it('shows the server message when login throws', async () => {
        const login = vi.fn().mockRejectedValue({ response: { data: { message: 'Account locked' } } });
        renderWithAuth(<Login />, { path: '/login', auth: { login } });
        await fillAndSubmit();
        expect(await screen.findByRole('alert')).toHaveTextContent('Account locked');
    });

    it('falls back to a generic message', async () => {
        renderWithAuth(<Login />, { path: '/login', auth: { login: vi.fn().mockRejectedValue(new Error('net')) } });
        await fillAndSubmit();
        expect(await screen.findByRole('alert')).toHaveTextContent('Login failed. Please try again.');
    });
});
