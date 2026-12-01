import React, { useContext, useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Landmark, Bell, Search, Menu as MenuIcon, LogOut, Settings, User, AlertTriangle, MessageSquare, LifeBuoy } from 'lucide-react';
import { AuthContext } from '../context/authContextObject';
import BankingService from '../services/BankingService';
import { menuFor, isAdmin } from './menu';
import { formatDate } from '../utils/format';

// Signed-in shell: sidebar menu, top bar (search, notifications, profile),
// and the current page in <Outlet />.
const AppLayout = () => {
    const { user, logout } = useContext(AuthContext);
    const navigate = useNavigate();
    const location = useLocation();
    const [menuOpen, setMenuOpen] = useState(false);
    const [panel, setPanel] = useState(null); // 'notifications' | 'profile' | null
    const [showLogout, setShowLogout] = useState(false);
    const [notifications, setNotifications] = useState([]);
    const [query, setQuery] = useState('');

    // Close menus when the page changes (render-time reset, no effect needed).
    const [lastPath, setLastPath] = useState(location.pathname);
    if (lastPath !== location.pathname) {
        setLastPath(location.pathname);
        setMenuOpen(false);
        setPanel(null);
        setQuery('');
    }

    useEffect(() => {
        if (!user?.userId) return undefined;
        const load = async () => {
            try {
                setNotifications(await BankingService.getNotifications(user.userId));
            } catch (err) {
                console.error('Failed to fetch notifications:', err);
            }
        };
        // Now and every 15 seconds; load handles its own errors.
        void load();
        const id = setInterval(load, 15000);
        return () => clearInterval(id);
    }, [user]);

    const groups = menuFor(user);
    const matches = query.trim()
        ? groups.flatMap((g) => g.items).filter((i) => i.label.toLowerCase().includes(query.trim().toLowerCase()))
        : [];
    const name = user?.username || 'Guest';
    const toggle = (which) => setPanel((p) => (p === which ? null : which));

    const confirmLogout = () => {
        logout();
        void navigate('/login');
    };

    return (
        <div className={`cb-shell${menuOpen ? ' menu-open' : ''}`}>
            <aside className="cb-sidebar" aria-label="Main menu">
                <Link to="/dashboard" className="cb-brand">
                    <span className="cb-brand-mark"><Landmark size={22} /></span>
                    CloudBank
                </Link>
                <nav className="cb-nav">
                    {groups.map((g) => (
                        <div key={g.group}>
                            <div className="cb-nav-group">{g.group}</div>
                            {g.items.map((item) => {
                                const Icon = item.icon;
                                return (
                                    <NavLink key={item.to} to={item.to} end={item.end}
                                        className={({ isActive }) => `cb-nav-link${isActive ? ' active' : ''}`}>
                                        <Icon size={18} /> {item.label}
                                        {item.badge && <span className="cb-nav-badge">{item.badge}</span>}
                                    </NavLink>
                                );
                            })}
                        </div>
                    ))}
                </nav>
                <div className="cb-sidebar-foot">Secured with TLS · Demo bank</div>
            </aside>
            <button type="button" className="cb-backdrop border-0" aria-label="Close menu" onClick={() => setMenuOpen(false)} />

            <div className="cb-main">
                <header className="cb-topbar">
                    <button type="button" className="cb-icon-btn cb-menu-toggle" aria-label="Open menu" onClick={() => setMenuOpen(true)}>
                        <MenuIcon size={20} />
                    </button>
                    <div className="cb-search">
                        <Search size={17} />
                        <input className="form-control" placeholder="Search menus: accounts, loans, cards…" aria-label="Search"
                            value={query} onChange={(e) => setQuery(e.target.value)} />
                        {query.trim() && (
                            <div className="cb-search-results">
                                {matches.length === 0
                                    ? <div className="px-3 py-2 text-muted-cb small">No menu matches “{query}”</div>
                                    : matches.map((m) => <Link key={m.to} to={m.to}>{m.label}</Link>)}
                            </div>
                        )}
                    </div>

                    <div className="ms-auto d-flex align-items-center gap-2 position-relative">
                        <Link to="/dashboard/support" className="cb-icon-btn d-none d-md-grid" title="Help & Support" aria-label="Help">
                            <LifeBuoy size={19} />
                        </Link>
                        <div className="position-relative">
                            <button type="button" className="cb-icon-btn" aria-label="Notifications" onClick={() => toggle('notifications')}>
                                <Bell size={19} />
                                {notifications.length > 0 && <span className="cb-dot">{notifications.length}</span>}
                            </button>
                            {panel === 'notifications' && (
                                <div className="cb-popover">
                                    <div className="d-flex justify-content-between align-items-center px-3 py-2 border-bottom">
                                        <strong>Notifications</strong>
                                        <span className="cb-pill">{notifications.length} new</span>
                                    </div>
                                    <div style={{ maxHeight: 340, overflowY: 'auto' }}>
                                        {notifications.length === 0 ? (
                                            <div className="cb-empty py-4">
                                                <MessageSquare size={22} className="mb-2 opacity-50" />
                                                <div className="small">No new notifications</div>
                                            </div>
                                        ) : notifications.slice(0, 6).map((n) => (
                                            <div key={n.id ?? `${n.timestamp}-${n.message}`} className="px-3 py-2 border-bottom">
                                                <div className="small fw-medium">{n.message}</div>
                                                <div className="text-muted-cb" style={{ fontSize: '.72rem' }}>{formatDate(n.timestamp, true)}</div>
                                            </div>
                                        ))}
                                    </div>
                                    <Link to="/dashboard/notifications" className="cb-popover-item justify-content-center fw-semibold">View all</Link>
                                </div>
                            )}
                        </div>
                        <div className="position-relative">
                            <button type="button" className="cb-profile-btn" aria-label="Profile menu" onClick={() => toggle('profile')}>
                                <span className="cb-avatar">{user?.username ? user.username.charAt(0).toUpperCase() : <User size={18} />}</span>
                                <span className="d-none d-md-block text-start lh-sm">
                                    <span className="d-block fw-semibold">{name}</span>
                                    <span className="d-block text-muted-cb small">{isAdmin(user) ? 'Bank admin' : `Customer ID ${user?.userId ?? '-'}`}</span>
                                </span>
                            </button>
                            {panel === 'profile' && (
                                <div className="cb-popover" style={{ width: 230 }}>
                                    <Link to="/dashboard/settings" className="cb-popover-item"><Settings size={16} /> Profile &amp; Settings</Link>
                                    <button type="button" className="cb-popover-item text-danger" onClick={() => { setPanel(null); setShowLogout(true); }}>
                                        <LogOut size={16} /> Sign out
                                    </button>
                                </div>
                            )}
                        </div>
                    </div>
                </header>

                <main className="cb-content">
                    <Outlet />
                </main>
            </div>

            {showLogout && (
                <div className="modal d-block" tabIndex="-1" role="dialog" style={{ background: 'rgba(11,37,69,.5)' }}>
                    <div className="modal-dialog modal-dialog-centered" role="document">
                        <div className="modal-content border-0 rounded-4 shadow-lg">
                            <div className="modal-body p-4 text-center">
                                <div className="mb-3 text-warning"><AlertTriangle size={44} /></div>
                                <h4 className="mb-2">Ready to Leave?</h4>
                                <p className="text-muted-cb mb-4">You'll need to sign in again to access your accounts.</p>
                                <div className="d-flex justify-content-center gap-3">
                                    <button type="button" className="btn btn-light border px-4" onClick={() => setShowLogout(false)}>Cancel</button>
                                    <button type="button" className="btn btn-danger px-4" onClick={confirmLogout}>Yes, Log Out</button>
                                </div>
                            </div>
                        </div>
                    </div>
                </div>
            )}
        </div>
    );
};

export default AppLayout;
