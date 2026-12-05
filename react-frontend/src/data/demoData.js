// DEMO DATA: products that have no backend service yet (cards, deposits,
// loans, investments, billers, offers, FAQs). Pages that use it say so on
// screen ("Demo data"). Replace with API calls when those services exist.

export const cards = [
    { id: 'c1', type: 'Debit', network: 'VISA', name: 'Platinum Debit', number: '4214 •••• •••• 8841', expiry: '08/29', limit: 100000, used: 18450, theme: 'navy' },
    { id: 'c2', type: 'Credit', network: 'Mastercard', name: 'Rewards Credit', number: '5321 •••• •••• 1207', expiry: '03/28', limit: 250000, used: 64320, theme: 'teal', dueDate: '2026-12-18', minDue: 3216 },
    { id: 'c3', type: 'Credit', network: 'RuPay', name: 'Travel Select', number: '6521 •••• •••• 5530', expiry: '11/30', limit: 150000, used: 12890, theme: 'violet', dueDate: '2026-12-22', minDue: 645 },
];

export const deposits = [
    { id: 'd1', type: 'Fixed Deposit', amount: 200000, rate: 7.1, tenureMonths: 24, opened: '2025-06-15', maturity: '2027-06-15' },
    { id: 'd2', type: 'Recurring Deposit', amount: 5000, rate: 6.8, tenureMonths: 36, opened: '2025-01-05', maturity: '2028-01-05', monthly: true },
    { id: 'd3', type: 'Tax Saver FD', amount: 150000, rate: 6.9, tenureMonths: 60, opened: '2024-03-28', maturity: '2029-03-28' },
];

export const loans = [
    { id: 'l1', type: 'Home Loan', principal: 4500000, outstanding: 3820450, rate: 8.4, emi: 38760, tenureMonths: 240, paidMonths: 34, nextDue: '2026-12-05' },
    { id: 'l2', type: 'Car Loan', principal: 800000, outstanding: 412300, rate: 9.1, emi: 16650, tenureMonths: 60, paidMonths: 29, nextDue: '2026-12-10' },
];

export const loanProducts = [
    { type: 'Personal Loan', rate: 10.5, maxAmount: 2500000 },
    { type: 'Home Loan', rate: 8.4, maxAmount: 50000000 },
    { type: 'Car Loan', rate: 9.1, maxAmount: 3000000 },
    { type: 'Education Loan', rate: 9.6, maxAmount: 4000000 },
];

export const investments = [
    { id: 'i1', name: 'Nifty 50 Index Fund', category: 'Equity', invested: 120000, current: 148320 },
    { id: 'i2', name: 'Short Duration Debt Fund', category: 'Debt', invested: 80000, current: 86410 },
    { id: 'i3', name: 'Sovereign Gold Bond 2031', category: 'Gold', invested: 50000, current: 61250 },
    { id: 'i4', name: 'Flexi Cap Fund', category: 'Equity', invested: 60000, current: 57980 },
];

export const billers = [
    { id: 'electricity', name: 'Electricity', icon: 'Zap' },
    { id: 'mobile', name: 'Mobile Recharge', icon: 'Smartphone' },
    { id: 'broadband', name: 'Broadband', icon: 'Wifi' },
    { id: 'water', name: 'Water', icon: 'Droplets' },
    { id: 'gas', name: 'Piped Gas', icon: 'Flame' },
    { id: 'insurance', name: 'Insurance', icon: 'Shield' },
];

export const offers = [
    { id: 'o1', title: 'Pre-approved personal loan', text: 'Up to ₹5,00,000 at 10.5% p.a. Instant disbursal.', to: '/dashboard/loans' },
    { id: 'o2', title: 'FD rates up to 7.1%', text: 'Lock in a higher rate for 24 months.', to: '/dashboard/deposits' },
];

export const faqs = [
    { q: 'How do I transfer money to another account?', a: 'Open Transfers, pick the account to pay from, enter the receiver\'s account number (it starts with CB) and the amount. The money moves instantly and both accounts get a notification.' },
    { q: 'Where can I see my statement?', a: 'Transactions shows the history of all your accounts. Filter by account, type or text, and download it as a CSV file.' },
    { q: 'How do I open a new account?', a: 'Go to Accounts and choose Open account. Pick Savings, Current or Salary and an optional opening deposit.' },
    { q: 'Is my session secure?', a: 'Yes. The site uses HTTPS, you sign in with a token that expires, and every request to the bank is checked by the gateway.' },
];
