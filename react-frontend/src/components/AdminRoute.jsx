import React, { useContext } from 'react';
import { Navigate, Outlet } from 'react-router-dom';
import { AuthContext } from '../context/authContextObject';
import { isAdmin } from '../layout/menu';

// Pages for bank admins only. Others go back to their dashboard; the
// services themselves also refuse non-admins (403).
const AdminRoute = () => {
    const { user } = useContext(AuthContext);
    return isAdmin(user) ? <Outlet /> : <Navigate to="/dashboard" replace />;
};

export default AdminRoute;
