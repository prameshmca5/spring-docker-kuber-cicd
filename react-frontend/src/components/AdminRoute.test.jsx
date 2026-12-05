import React from 'react';
import { describe, it, expect } from 'vitest';
import { screen } from '@testing-library/react';
import { Route } from 'react-router-dom';
import AdminRoute from './AdminRoute';
import { renderWithAuth } from '../test/utils';

const routes = [
    <Route key="a" element={<AdminRoute />}><Route path="/dashboard/customers" element={<div>Customer records</div>} /></Route>,
];

describe('AdminRoute', () => {
    it('lets bank admins in', () => {
        renderWithAuth(<div />, { path: '/dashboard/customers', routePath: '/unused', extraRoutes: routes,
            auth: { user: { username: 'bankadmin', role: 'ROLE_ADMIN' } } });
        expect(screen.getByText('Customer records')).toBeInTheDocument();
    });

    it('sends customers back to the dashboard', () => {
        renderWithAuth(<div />, { path: '/dashboard/customers', routePath: '/unused', extraRoutes: routes,
            auth: { user: { username: 'alice', role: 'ROLE_USER' } } });
        expect(screen.getByText('Page: /dashboard')).toBeInTheDocument();
    });
});
