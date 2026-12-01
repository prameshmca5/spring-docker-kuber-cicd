import {
    LayoutDashboard, Wallet, ArrowLeftRight, Receipt, FileText, CreditCard, PiggyBank, HandCoins, TrendingUp,
    UsersRound, Briefcase, Bell, Settings, LifeBuoy,
} from 'lucide-react';

// The sidebar menu, grouped like an internet-banking portal. Also used by the
// top bar's search ("go to ...").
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
    { group: 'Bank admin', items: [
        { to: '/dashboard/customers', label: 'Customers', icon: UsersRound },
        { to: '/dashboard/employees', label: 'Employees', icon: Briefcase },
    ] },
    { group: 'Account', items: [
        { to: '/dashboard/notifications', label: 'Notifications', icon: Bell },
        { to: '/dashboard/settings', label: 'Profile & Settings', icon: Settings },
        { to: '/dashboard/support', label: 'Help & Support', icon: LifeBuoy },
    ] },
];

export const menuItems = menu.flatMap((g) => g.items);
export default menu;
