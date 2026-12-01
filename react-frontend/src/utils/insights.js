const monthKey = (d) => `${d.getFullYear()}-${d.getMonth()}`;

// Debits per month for the last six months, oldest first.
export const spendingByMonth = (transactions, now = new Date()) => {
    const months = Array.from({ length: 6 }, (_, i) => new Date(now.getFullYear(), now.getMonth() - 5 + i, 1));
    const totals = Object.fromEntries(months.map((m) => [monthKey(m), 0]));
    transactions.filter((t) => t.type === 'DEBIT').forEach((t) => {
        const k = monthKey(new Date(t.timestamp));
        if (k in totals) totals[k] += t.amount;
    });
    return months.map((m) => ({ label: m.toLocaleString('en-IN', { month: 'short' }), total: totals[monthKey(m)] }));
};

// Statement rows as CSV (quoted; numbers maps accountId → account number).
export const toCsv = (rows, numbers) => {
    const esc = (v) => `"${String(v ?? '').replace(/"/g, '""')}"`;
    return ['Date,Account,Description,Type,Amount',
        ...rows.map((t) => [t.timestamp, numbers[t.accountId], t.description, t.type, t.amount].map(esc).join(','))].join('\n');
};
