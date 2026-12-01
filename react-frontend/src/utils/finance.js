// Calculators used by the Deposits and Loans pages.

// Monthly EMI for a loan: P·r·(1+r)^n / ((1+r)^n − 1), r = monthly rate.
export const emi = (principal, annualRatePct, months) => {
    const p = Number(principal), n = Number(months), r = Number(annualRatePct) / 12 / 100;
    if (!(p > 0) || !(n > 0)) return 0;
    if (r === 0) return p / n;
    const f = (1 + r) ** n;
    return (p * r * f) / (f - 1);
};

// Fixed deposit maturity with quarterly compounding (how most banks quote FDs).
export const fdMaturity = (principal, annualRatePct, months) => {
    const p = Number(principal), years = Number(months) / 12, r = Number(annualRatePct) / 100;
    if (!(p > 0) || !(years > 0)) return 0;
    return p * (1 + r / 4) ** (4 * years);
};

export const round2 = (x) => Math.round(x * 100) / 100;

// Same limits account-service enforces (domain/AccountType.java), shown up front.
export const LIMITS = {
    SAVINGS: { perTransfer: 100000, daily: 200000 },
    SALARY: { perTransfer: 100000, daily: 200000 },
    CURRENT: { perTransfer: 500000, daily: 1000000 },
};
