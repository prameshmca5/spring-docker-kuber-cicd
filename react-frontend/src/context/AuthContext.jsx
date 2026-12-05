import React, { useState, useEffect, useMemo } from 'react';
import axios from 'axios';
import { AuthContext } from './authContextObject';

// The user is read from the JWT payload (base64 JSON). Returns null when the
// token is missing or malformed.
const decodeUser = (token) => {
    if (!token) return null;
    try {
        const payload = JSON.parse(atob(token.split('.')[1]));
        return { username: payload.sub, id: payload.userId, userId: payload.userId, role: payload.role };
    } catch {
        console.error("Invalid token format");
        return null;
    }
};

// A stored token that can't be decoded is dropped at startup.
const initialToken = () => {
    const stored = localStorage.getItem('token') || '';
    return decodeUser(stored) ? stored : '';
};

export const AuthProvider = ({ children }) => {
    const [token, setToken] = useState(initialToken);
    // Derived from the token during render, not copied into state by an effect.
    const user = useMemo(() => decodeUser(token), [token]);

    // Global Axios interceptor for authenticated requests
    useEffect(() => {
        const interceptor = axios.interceptors.request.use((config) => {
            if (token) {
                config.headers.Authorization = `Bearer ${token}`;
            }
            return config;
        });

        return () => {
            axios.interceptors.request.eject(interceptor);
        };
    }, [token]);

    // Keep localStorage in step with the token (an external system, so an effect).
    useEffect(() => {
        if (token) {
            localStorage.setItem('token', token);
        } else {
            localStorage.removeItem('token');
        }
    }, [token]);

    const login = async (username, password) => {
        const response = await axios.post('/api/v1/auth/login', { username, password });
        const newToken = response.data?.token;
        if (newToken && decodeUser(newToken)) {
            setToken(newToken);
            return true;
        }
        return false;
    };

    const register = async (username, email, password) => {
        const response = await axios.post('/api/v1/auth/register', { username, email, password, role: 'USER' });
        return response.data;
    };

    const logout = () => {
        setToken('');
    };

    return (
        <AuthContext.Provider value={{ user, token, login, register, logout, loading: false }}>
            {children}
        </AuthContext.Provider>
    );
};
