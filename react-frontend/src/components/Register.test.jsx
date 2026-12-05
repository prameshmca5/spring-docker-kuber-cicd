import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { screen, act } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Register from './Register';
import { renderWithAuth } from '../test/utils';

const fill = async (user, confirm = 'pw123') => {
    await user.type(screen.getByPlaceholderText('Username'), 'bob');
    await user.type(screen.getByPlaceholderText('Email Address'), 'bob@example.com');
    await user.type(screen.getByPlaceholderText('Password'), 'pw123');
    await user.type(screen.getByPlaceholderText('Confirm'), confirm);
    await user.click(screen.getByRole('button', { name: /register now/i }));
};

describe('Register', () => {
    it('rejects mismatched passwords without calling the API', async () => {
        const register = vi.fn();
        renderWithAuth(<Register />, { path: '/register', auth: { register } });
        await fill(userEvent.setup(), 'other');
        expect(screen.getByRole('alert')).toHaveTextContent('Passwords do not match');
        expect(register).not.toHaveBeenCalled();
    });

    it('registers, then redirects to login after 2 seconds', async () => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        try {
            const register = vi.fn().mockResolvedValue({});
            renderWithAuth(<Register />, { path: '/register', auth: { register } });
            await fill(userEvent.setup({ advanceTimers: vi.advanceTimersByTime }));
            expect(register).toHaveBeenCalledWith('bob', 'bob@example.com', 'pw123');
            expect(await screen.findByText(/registration successful/i)).toBeInTheDocument();
            await act(async () => { vi.advanceTimersByTime(2000); });
            expect(screen.getByText('Page: /login')).toBeInTheDocument();
        } finally {
            vi.useRealTimers();
        }
    });

    it('shows the server error', async () => {
        const register = vi.fn().mockRejectedValue({ response: { data: 'Username taken' } });
        renderWithAuth(<Register />, { path: '/register', auth: { register } });
        await fill(userEvent.setup());
        expect(await screen.findByRole('alert')).toHaveTextContent('Username taken');
    });

    it('falls back to a generic error', async () => {
        renderWithAuth(<Register />, { path: '/register', auth: { register: vi.fn().mockRejectedValue(new Error('x')) } });
        await fill(userEvent.setup());
        expect(await screen.findByRole('alert')).toHaveTextContent('Failed to register account.');
    });
});
