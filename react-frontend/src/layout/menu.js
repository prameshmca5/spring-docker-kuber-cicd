import {
    LayoutDashboard, Wallet, ArrowLeftRight, Receipt, FileText, CreditCard, PiggyBank, HandCoins, TrendingUp,
    UsersRound, Briefcase, Bell, Settings, LifeBuoy, Scale,
} from 'lucide-react';

// The sidebar menu, grouped like an internet-banking portal. Also used by the
// top bar's search ("go to ..."). adminOnly groups need ROLE_ADMIN (the
// services enforce it too; hiding them is only for a tidy menu).
const menu = [
    { group: 'Overview', items: [
        { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard, end: true },
    ] },
    { group: 'Banking', items: [
        { to: '/dashboard/accounts', label: 'Accounts', icon: Wallet },
        { to: '/dashboard/transactions', label: 'Transactions', icon: FileText },
        { to: '/dashboard/transfers', label: 'Transfers', icon: ArrowLeftRight },
        { to: '/dashboard/payments', label: 'Bill Payments', icon: Receipt },
        { to: '/dashboard/cards', label: 'Cards', icon: CreditCard },
    ] },
    { group: 'Grow your money', items: [
        { to: '/dashboard/deposits', label: 'Deposits', icon: PiggyBank },
        { to: '/dashboard/loans', label: 'Loans', icon: HandCoins, badge: 'Offer' },
        { to: '/dashboard/investments', label: 'Investments', icon: TrendingUp },
    ] },
    { group: 'Bank admin', adminOnly: true, items: [
        { to: '/dashboard/customers', label: 'Customers', icon: UsersRound },
        { to: '/dashboard/employees', label: 'Employees', icon: Briefcase },
        { to: '/dashboard/ledger', label: 'Ledger health', icon: Scale },
    ] },
    { group: 'Account', items: [
        { to: '/dashboard/notifications', label: 'Notifications', icon: Bell },
        { to: '/dashboard/settings', label: 'Profile & Settings', icon: Settings },
        { to: '/dashboard/support', label: 'Help & Support', icon: LifeBuoy },
    ] },
];

export const isAdmin = (user) => user?.role === 'ROLE_ADMIN';

// The groups this user may see (Bank admin only for ROLE_ADMIN).
export const menuFor = (user) => menu.filter((g) => !g.adminOnly || isAdmin(user));

export default menu;
