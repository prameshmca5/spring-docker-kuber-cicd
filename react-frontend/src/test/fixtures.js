// Sample API responses shared by the page tests.
export const user = { username: 'alice', id: 7, userId: 7, role: 'ROLE_USER' };

export const accounts = [
    { id: 1, customerId: 7, accountType: 'SAVINGS', balance: 52000, accountNumber: 'CB0000000001', createdAt: '2026-01-10T10:00:00' },
    { id: 2, customerId: 7, accountType: 'CURRENT', balance: 8000, accountNumber: 'CB0000000002', createdAt: '2026-03-01T10:00:00' },
];

const now = new Date();
const iso = (daysAgo) => new Date(now.getFullYear(), now.getMonth(), now.getDate() - daysAgo, 10).toISOString();

export const transactions = [
    { id: 13, accountId: 1, amount: 2500, type: 'DEBIT', description: 'Transfer to CB0000000009 - Rent', timestamp: iso(0) },
    { id: 12, accountId: 2, amount: 85000, type: 'CREDIT', description: 'Salary', timestamp: iso(0) },
    { id: 11, accountId: 1, amount: 499, type: 'DEBIT', description: null, timestamp: iso(40) },
];
