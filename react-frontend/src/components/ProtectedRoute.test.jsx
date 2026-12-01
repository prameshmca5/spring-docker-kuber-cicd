import React from 'react';
import { describe, it, expect } from 'vitest';
import { Route } from 'react-router-dom';
import { screen } from '@testing-library/react';
import ProtectedRoute from './ProtectedRoute';
import { renderWithAuth } from '../test/utils';

const routes = (
    <Route path="/dashboard" element={<ProtectedRoute />}>
        <Route index element={<div>Secret dashboard</div>} />
    </Route>
);

describe('ProtectedRoute', () => {
    it('redirects to /login without a token', () => {
        renderWithAuth(<div />, { path: '/dashboard', routePath: '/unused', extraRoutes: [routes] });
        expect(screen.getByText('Page: /login')).toBeInTheDocument();
    });

    it('renders the child route with a token', () => {
        renderWithAuth(<div />, { path: '/dashboard', routePath: '/unused', extraRoutes: [routes], auth: { token: 't' } });
        expect(screen.getByText('Secret dashboard')).toBeInTheDocument();
    });
});
