import React, { useState, useContext } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { AuthContext } from '../context/authContextObject';
import { ShieldCheck, User, Lock, ArrowRight, Landmark, Zap } from 'lucide-react';

const AuthArt = () => (
    <div className="cb-auth-art">
        <Link to="/" className="d-flex align-items-center gap-2 text-white text-decoration-none fw-bold fs-4">
            <span className="cb-brand-mark"><Landmark size={22} /></span> CloudBank
        </Link>
        <div>
            <h2 className="display-6 fw-bold mb-3">Your bank, in your pocket.</h2>
            <p className="opacity-75 mb-4">Accounts, instant transfers, cards, deposits and loans with one secure login.</p>
            <div className="d-flex flex-column gap-2 small opacity-75">
                <span><ShieldCheck size={16} className="me-2" />Protected with HTTPS and signed tokens</span>
                <span><Zap size={16} className="me-2" />Instant transfers with alerts</span>
            </div>
        </div>
        <div className="small opacity-50">© CloudBank demo</div>
    </div>
);

const Login = () => {
    const [username, setUsername] = useState('');
    const [password, setPassword] = useState('');
    const [error, setError] = useState('');
    const { login } = useContext(AuthContext);
    const navigate = useNavigate();

    const handleLogin = async (e) => {
        e.preventDefault();
        try {
            const success = await login(username, password);
            if (success) {
                void navigate('/dashboard');
            } else {
                setError('Invalid username or password');
            }
        } catch (err) {
            setError(err.response?.data?.message || 'Login failed. Please try again.');
        }
    };

    return (
        <div className="cb-auth">
            <AuthArt />
            <div className="cb-auth-form">
                <div className="w-100" style={{ maxWidth: 400 }}>
                    <span className="cb-feature-icon mb-3"><ShieldCheck size={26} /></span>
                    <h1 className="h3 fw-bold mb-1" style={{ color: 'var(--cb-navy)' }}>Welcome Back</h1>
                    <p className="text-muted-cb mb-4">Sign in to internet banking</p>

                    {error && <div className="alert alert-danger py-2 small fw-medium" role="alert">{error}</div>}

                    <form onSubmit={handleLogin}>
                        <label className="form-label small fw-semibold" htmlFor="login-username"><User size={14} className="me-1" />Username</label>
                        <input id="login-username" type="text" className="form-control mb-3" placeholder="Username"
                            value={username} onChange={(e) => setUsername(e.target.value)} required autoComplete="username" />
                        <label className="form-label small fw-semibold" htmlFor="login-password"><Lock size={14} className="me-1" />Password</label>
                        <input id="login-password" type="password" className="form-control mb-4" placeholder="Password"
                            value={password} onChange={(e) => setPassword(e.target.value)} required autoComplete="current-password" />
                        <button type="submit" className="btn btn-primary btn-lg w-100 fw-semibold d-flex align-items-center justify-content-center gap-2">
                            Sign In <ArrowRight size={18} />
                        </button>
                    </form>
                    <p className="text-muted-cb small mt-4 mb-0">New to CloudBank? <Link to="/register" className="fw-bold text-decoration-none">Open an account</Link></p>
                </div>
            </div>
        </div>
    );
};

export default Login;
