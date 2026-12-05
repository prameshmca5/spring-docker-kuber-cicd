import React from 'react';
import { render } from '@testing-library/react';
import { MemoryRouter, Routes, Route, useLocation } from 'react-router-dom';
import { AuthContext } from '../context/authContextObject';

const LocationProbe = () => <div>Page: {useLocation().pathname}</div>;

// A JWT with the given payload (signature isn't checked by the frontend).
export const makeToken = (payload) =>
    `header.${btoa(JSON.stringify(payload))}.signature`;

// Renders `ui` at `path` with a fake AuthContext value. Every other route
// renders "Page: <path>" so tests can see where navigation went.
export const renderWithAuth = (ui, { auth = {}, path = '/', routePath = path, extraRoutes = [] } = {}) => {
    const value = { user: null, token: '', login: async () => false, register: async () => ({}), logout: () => {}, loading: false, ...auth };
    return render(
        <AuthContext.Provider value={value}>
            <MemoryRouter initialEntries={[path]}>
                <Routes>
                    <Route path={routePath} element={ui} />
                    {extraRoutes}
                    <Route path="*" element={<LocationProbe />} />
                </Routes>
            </MemoryRouter>
        </AuthContext.Provider>
    );
};

