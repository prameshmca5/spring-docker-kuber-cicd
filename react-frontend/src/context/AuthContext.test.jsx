import React, { useContext } from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, act, waitFor } from '@testing-library/react';
import axios from 'axios';
import { AuthProvider } from './AuthContext';
import { AuthContext } from './authContextObject';
import { makeToken } from '../test/utils';

let ctx;
const Consumer = () => {
    ctx = useContext(AuthContext);
    return <div>user: {ctx.user ? ctx.user.username : 'none'}</div>;
};
const renderProvider = () => render(<AuthProvider><Consumer /></AuthProvider>);

const goodToken = makeToken({ sub: 'alice', userId: 7, role: 'USER' });

describe('AuthProvider', () => {
    beforeEach(() => { ctx = undefined; });

    it('starts logged out without a stored token', () => {
        renderProvider();
        expect(screen.getByText('user: none')).toBeInTheDocument();
        expect(ctx.token).toBe('');
        expect(ctx.loading).toBe(false);
    });

    it('restores the user from a stored token', () => {
        localStorage.setItem('token', goodToken);
        renderProvider();
        expect(ctx.user).toEqual({ username: 'alice', id: 7, userId: 7, role: 'USER' });
        expect(screen.getByText('user: alice')).toBeInTheDocument();
    });

    it('drops a malformed stored token', () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        localStorage.setItem('token', 'not-a-jwt');
        renderProvider();
        expect(ctx.user).toBeNull();
        expect(ctx.token).toBe('');
        expect(localStorage.getItem('token')).toBeNull();
    });

    it('logs in, stores the token and sends it on later requests', async () => {
        const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { token: goodToken } });
        renderProvider();

        let ok;
        await act(async () => { ok = await ctx.login('alice', 'pw'); });

        expect(ok).toBe(true);
        expect(post).toHaveBeenCalledWith('/api/v1/auth/login', { username: 'alice', password: 'pw' });
        expect(ctx.user.username).toBe('alice');
        expect(localStorage.getItem('token')).toBe(goodToken);

        // The request interceptor adds the bearer token.
        const handler = axios.interceptors.request.handlers.filter(Boolean).at(-1);
        const config = handler.fulfilled({ headers: {} });
        expect(config.headers.Authorization).toBe(`Bearer ${goodToken}`);
    });

    it('rejects a login response without a usable token', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        const post = vi.spyOn(axios, 'post');
        renderProvider();

        post.mockResolvedValueOnce({ data: {} });
        await act(async () => { expect(await ctx.login('a', 'b')).toBe(false); });
        post.mockResolvedValueOnce({ data: { token: 'garbage' } });
        await act(async () => { expect(await ctx.login('a', 'b')).toBe(false); });

        expect(ctx.user).toBeNull();
    });

    it('does not add an Authorization header when logged out', () => {
        renderProvider();
        const handler = axios.interceptors.request.handlers.filter(Boolean).at(-1);
        expect(handler.fulfilled({ headers: {} }).headers.Authorization).toBeUndefined();
    });

    it('logs out and clears the stored token', async () => {
        localStorage.setItem('token', goodToken);
        renderProvider();
        act(() => ctx.logout());
        await waitFor(() => expect(ctx.user).toBeNull());
        expect(localStorage.getItem('token')).toBeNull();
    });

    it('registers through the auth API', async () => {
        const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: 'created' });
        renderProvider();
        let result;
        await act(async () => { result = await ctx.register('bob', 'bob@example.com', 'pw'); });
        expect(result).toBe('created');
        expect(post).toHaveBeenCalledWith('/api/v1/auth/register',
            { username: 'bob', email: 'bob@example.com', password: 'pw', role: 'USER' });
    });
});
