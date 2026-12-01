import { describe, it, expect } from 'vitest';
import { formatCurrency, formatDate, maskNumber, titleCase, errorMessage, errorDetails, newKey, greeting } from './format';
import { emi, fdMaturity, round2, LIMITS } from './finance';
import { spendingByMonth, toCsv } from './insights';

describe('format', () => {
    it('formats rupees, dates, numbers and names', () => {
        expect(formatCurrency(123456.5)).toBe('₹1,23,456.50');
        expect(formatCurrency(123456.5, { short: true })).toBe('₹1,23,457');
        expect(formatCurrency('x')).toBe('₹0.00');
        expect(formatDate(null)).toBe('-');
        expect(formatDate('not a date')).toBe('-');
        expect(formatDate('2026-12-01T09:30:00')).toBe('01 Dec 2026');
        expect(formatDate('2026-12-01T09:30:00', true)).toMatch(/01 Dec 2026.*09:30/i);
        expect(maskNumber('CB0000123456')).toBe('•••• 3456');
        expect(maskNumber(null)).toBe('-');
        expect(titleCase('SAVINGS')).toBe('Savings');
        expect(titleCase('ROLE_ADMIN')).toBe('Role Admin');
        expect(titleCase(undefined)).toBe('');
    });

    it('picks the most useful error message', () => {
        expect(errorMessage({ response: { data: { message: 'Bad' } } })).toBe('Bad');
        expect(errorMessage({ response: { data: 'Plain text' } })).toBe('Plain text');
        expect(errorMessage(new Error('x'), 'Fallback')).toBe('Fallback');
        expect(errorMessage(undefined)).toBe('Something went wrong. Please try again.');
    });

    it('reads the bank\'s reasons and makes idempotency keys', () => {
        expect(errorDetails({ response: { data: { details: ['a', 'b'] } } })).toEqual(['a', 'b']);
        expect(errorDetails(new Error('x'))).toEqual([]);
        const a = newKey(); const b = newKey();
        expect(a).not.toEqual(b);
        expect(a.length).toBeGreaterThan(8);
        const saved = globalThis.crypto.randomUUID;
        try {
            Object.defineProperty(globalThis.crypto, 'randomUUID', { value: undefined, configurable: true });
            expect(newKey()).toMatch(/^k-[0-9a-f]{32}$/);
        } finally {
            Object.defineProperty(globalThis.crypto, 'randomUUID', { value: saved, configurable: true });
        }
        expect(LIMITS.CURRENT.daily).toBe(1000000);
    });

    it('greets by time of day', () => {
        expect(greeting(new Date(2026, 0, 1, 8))).toBe('Good morning');
        expect(greeting(new Date(2026, 0, 1, 14))).toBe('Good afternoon');
        expect(greeting(new Date(2026, 0, 1, 20))).toBe('Good evening');
        expect(greeting()).toMatch(/^Good /);
    });
});

describe('finance', () => {
    it('computes EMI', () => {
        expect(round2(emi(500000, 10.5, 36))).toBe(16251.22);
        expect(emi(1200, 0, 12)).toBe(100);
        expect(emi(0, 10, 12)).toBe(0);
        expect(emi(1000, 10, 0)).toBe(0);
    });

    it('computes FD maturity with quarterly compounding', () => {
        expect(round2(fdMaturity(100000, 7.1, 24))).toBe(115114.2);
        expect(fdMaturity(0, 7, 12)).toBe(0);
        expect(fdMaturity(1000, 7, 0)).toBe(0);
    });
});

describe('insights', () => {
    it('totals debits per month for the last six months', () => {
        const now = new Date(2026, 11, 15);
        const months = spendingByMonth([
            { type: 'DEBIT', amount: 100, timestamp: new Date(2026, 11, 2).toISOString() },
            { type: 'DEBIT', amount: 50, timestamp: new Date(2026, 11, 3).toISOString() },
            { type: 'CREDIT', amount: 999, timestamp: new Date(2026, 11, 3).toISOString() },
            { type: 'DEBIT', amount: 70, timestamp: new Date(2026, 6, 3).toISOString() },   // Jul: month 1 of 6
            { type: 'DEBIT', amount: 5, timestamp: new Date(2025, 0, 3).toISOString() },    // too old
        ], now);
        expect(months.map((m) => m.label)).toEqual(['Jul', 'Aug', 'Sept', 'Oct', 'Nov', 'Dec'].map((m) => expect.stringMatching(new RegExp(`^${m.slice(0, 3)}`))));
        expect(months.map((m) => m.total)).toEqual([70, 0, 0, 0, 0, 150]);
        expect(spendingByMonth([]).length).toBe(6);
    });

    it('writes a quoted CSV', () => {
        const csv = toCsv([{ timestamp: 't1', accountId: 1, description: 'Say "hi"', type: 'DEBIT', amount: 5 },
            { timestamp: 't2', accountId: 2, description: null, type: 'CREDIT', amount: 7 }], { 1: 'CB1' });
        expect(csv.split('\n')).toEqual([
            'Date,Account,Description,Type,Amount',
            '"t1","CB1","Say ""hi""","DEBIT","5"',
            '"t2","","","CREDIT","7"',
        ]);
    });
});
