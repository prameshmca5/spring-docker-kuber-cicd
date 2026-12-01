import React, { useState, useContext } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { AuthContext } from '../context/authContextObject';
import { ShieldCheck, User, Lock, Mail, ArrowRight, Landmark, Zap } from 'lucide-react';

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

const Register = () => {
    const [formData, setFormData] = useState({
        username: '',
        email: '',
        password: '',
        confirmPassword: ''
    });
    const [error, setError] = useState('');
    const [success, setSuccess] = useState('');
    const { register } = useContext(AuthContext);
    const navigate = useNavigate();

    const handleChange = (e) => {
        setFormData({ ...formData, [e.target.name]: e.target.value });
    };

    const handleRegister = async (e) => {
        e.preventDefault();
        setError('');

        if (formData.password !== formData.confirmPassword) {
            setError("Passwords do not match");
            return;
        }

        try {
            await register(formData.username, formData.email, formData.password);
            setSuccess('Registration successful! Redirecting to login...');
            setTimeout(() => navigate('/login'), 2000);
        } catch (err) {
            setError(err.response?.data || 'Failed to register account.');
        }
    };

    return (
        <div className="cb-auth">
            <AuthArt />
            <div className="cb-auth-form">
                <div className="w-100" style={{ maxWidth: 420 }}>
                    <h1 className="h3 fw-bold mb-1" style={{ color: 'var(--cb-navy)' }}>Create Account</h1>
                    <p className="text-muted-cb mb-4">Join CloudBank in under a minute</p>

                    {error && <div className="alert alert-danger py-2 small fw-medium" role="alert">{error}</div>}
                    {success && <div className="alert alert-success py-2 small fw-medium" role="alert">{success}</div>}

                    <form onSubmit={handleRegister}>
                        <label className="form-label small fw-semibold" htmlFor="reg-username"><User size={14} className="me-1" />Username</label>
                        <input id="reg-username" type="text" name="username" className="form-control mb-3" placeholder="Username"
                            value={formData.username} onChange={handleChange} required autoComplete="username" />
                        <label className="form-label small fw-semibold" htmlFor="reg-email"><Mail size={14} className="me-1" />Email</label>
                        <input id="reg-email" type="email" name="email" className="form-control mb-3" placeholder="Email Address"
                            value={formData.email} onChange={handleChange} required autoComplete="email" />
                        <div className="row g-3 mb-1">
                            <div className="col-sm-6">
                                <label className="form-label small fw-semibold" htmlFor="reg-password"><Lock size={14} className="me-1" />Password</label>
                                <input id="reg-password" type="password" name="password" className="form-control mb-3" placeholder="Password"
                                    value={formData.password} onChange={handleChange} required autoComplete="new-password" />
                            </div>
                            <div className="col-sm-6">
                                <label className="form-label small fw-semibold" htmlFor="reg-confirm"><Lock size={14} className="me-1" />Confirm</label>
                                <input id="reg-confirm" type="password" name="confirmPassword" className="form-control mb-3" placeholder="Confirm"
                                    value={formData.confirmPassword} onChange={handleChange} required autoComplete="new-password" />
                            </div>
                        </div>
                        <button type="submit" className="btn btn-primary btn-lg w-100 fw-semibold d-flex align-items-center justify-content-center gap-2">
                            Register Now <ArrowRight size={18} />
                        </button>
                    </form>
                    <p className="text-muted-cb small mt-4 mb-0">Already have an account? <Link to="/login" className="fw-bold text-decoration-none">Sign in</Link></p>
                </div>
            </div>
        </div>
    );
};

export default Register;
