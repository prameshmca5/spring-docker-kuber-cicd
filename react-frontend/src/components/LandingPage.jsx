import React from 'react';
import { Link } from 'react-router-dom';
import { Landmark, ShieldCheck, Zap, Smartphone, ArrowRight, Wallet, PiggyBank, HandCoins, CreditCard, TrendingUp, Receipt } from 'lucide-react';

const products = [
    { icon: Wallet, title: 'Savings & Current', text: 'Zero-balance savings, salary and current accounts, opened in seconds.' },
    { icon: CreditCard, title: 'Cards', text: 'Debit and credit cards you can freeze or limit from the app.' },
    { icon: PiggyBank, title: 'Deposits', text: 'Fixed and recurring deposits with rates up to 7.1% p.a.' },
    { icon: HandCoins, title: 'Loans', text: 'Home, car and personal loans with an instant EMI calculator.' },
    { icon: TrendingUp, title: 'Investments', text: 'Mutual funds, bonds and gold in one portfolio view.' },
    { icon: Receipt, title: 'Bill Payments', text: 'Electricity, mobile, broadband and more, from any account.' },
];

const LandingPage = () => (
    <div className="min-vh-100 d-flex flex-column">
        <nav className="cb-public-nav py-3">
            <div className="container d-flex align-items-center justify-content-between">
                <Link to="/" className="d-flex align-items-center gap-2 text-decoration-none fw-bold fs-4" style={{ color: 'var(--cb-navy)' }}>
                    <span className="cb-brand-mark"><Landmark size={22} /></span> CloudBank
                </Link>
                <div className="d-none d-md-flex gap-4 small fw-semibold">
                    <a href="#products" className="text-decoration-none text-dark">Products</a>
                    <a href="#security" className="text-decoration-none text-dark">Security</a>
                    <Link to="/register" className="text-decoration-none text-dark">Open an account</Link>
                </div>
                <div className="d-flex gap-2">
                    <Link to="/login" className="btn btn-outline-primary px-3">Login</Link>
                    <Link to="/register" className="btn btn-primary px-3 d-none d-sm-inline-block">Get started</Link>
                </div>
            </div>
        </nav>

        <header className="cb-public-hero py-5">
            <div className="container py-lg-5">
                <div className="row align-items-center g-5">
                    <div className="col-lg-6">
                        <span className="cb-pill mb-3" style={{ background: 'rgba(255,255,255,.12)', color: '#fff' }}>Internet banking, reimagined</span>
                        <h1 className="display-5 fw-bold mb-3">Banking that moves at the speed of you</h1>
                        <p className="lead opacity-75 mb-4">Accounts, instant transfers, cards, deposits, loans and investments in one secure place.</p>
                        <div className="d-flex flex-wrap gap-3">
                            <Link to="/register" className="btn btn-accent btn-lg px-4">Open an account <ArrowRight size={18} className="ms-1" /></Link>
                            <Link to="/login" className="btn btn-outline-light btn-lg px-4">Go to Dashboard</Link>
                        </div>
                    </div>
                    <div className="col-lg-6 d-none d-lg-block">
                        <div className="cb-bankcard navy ms-auto" style={{ maxWidth: 380 }}>
                            <div className="d-flex justify-content-between"><span className="fw-semibold">CloudBank Platinum</span><span className="fw-bold">VISA</span></div>
                            <div className="cb-chip" />
                            <div className="num">4214 •••• •••• 8841</div>
                            <div className="d-flex justify-content-between small"><span>Debit card</span><span>Valid thru 08/29</span></div>
                        </div>
                    </div>
                </div>
            </div>
        </header>

        <section id="products" className="container py-5">
            <div className="text-center mb-5">
                <h2 className="fw-bold" style={{ color: 'var(--cb-navy)' }}>Everything your money needs</h2>
                <p className="text-muted-cb">One login for every product.</p>
            </div>
            <div className="row g-4">
                {products.map(({ icon: Icon, title, text }) => (
                    <div key={title} className="col-md-6 col-lg-4">
                        <div className="cb-card cb-card-body h-100">
                            <span className="cb-feature-icon mb-3"><Icon size={26} /></span>
                            <h3 className="h5 fw-bold">{title}</h3>
                            <p className="text-muted-cb mb-0">{text}</p>
                        </div>
                    </div>
                ))}
            </div>
        </section>

        <section id="security" className="py-5" style={{ background: '#fff' }}>
            <div className="container">
                <div className="row g-4 text-center">
                    {[
                        { icon: ShieldCheck, title: 'Bank-grade security', text: 'HTTPS everywhere, signed tokens and per-service secrets.' },
                        { icon: Zap, title: 'Instant transfers', text: 'Money moves between accounts in real time, with alerts.' },
                        { icon: Smartphone, title: 'Works everywhere', text: 'Designed for phones, tablets and desktops.' },
                    ].map(({ icon: Icon, title, text }) => (
                        <div key={title} className="col-md-4">
                            <span className="cb-feature-icon mb-3 mx-auto"><Icon size={26} /></span>
                            <h3 className="h6 fw-bold">{title}</h3>
                            <p className="text-muted-cb small mb-0">{text}</p>
                        </div>
                    ))}
                </div>
            </div>
        </section>

        <footer className="py-4 mt-auto" style={{ background: 'var(--cb-navy)', color: '#9fb0c8' }}>
            <div className="container d-flex flex-wrap justify-content-between gap-2 small">
                <span>© {new Date().getFullYear()} CloudBank. A demo banking platform.</span>
                <span>Microservices on Kubernetes · Spring Boot · React</span>
            </div>
        </footer>
    </div>
);

export default LandingPage;
