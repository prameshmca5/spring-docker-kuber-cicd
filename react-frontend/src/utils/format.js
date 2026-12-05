// Formatting shared by every page (Indian rupees and dates, en-IN).
const inr = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2 });
const inrShort = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });

export const formatCurrency = (value, { short = false } = {}) =>
    (short ? inrShort : inr).format(Number(value) || 0);

export const formatDate = (value, withTime = false) => {
    if (!value) return '-';
    const d = new Date(value);
    if (Number.isNaN(d.getTime())) return '-';
    return d.toLocaleString('en-IN', withTime
        ? { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' }
        : { day: '2-digit', month: 'short', year: 'numeric' });
};

// "CB0000123456" -> "•••• 3456"
export const maskNumber = (value) => (value ? `•••• ${String(value).slice(-4)}` : '-');

export const titleCase = (value) =>
    String(value || '').toLowerCase().replace(/(^|[\s_-])(\w)/g, (_, sep, c) => `${sep === '_' ? ' ' : sep}${c.toUpperCase()}`);

// Message to show for a failed API call.
export const errorMessage = (err, fallback = 'Something went wrong. Please try again.') =>
    err?.response?.data?.message || (typeof err?.response?.data === 'string' && err.response.data) || fallback;

// The reasons the bank gave (ApiError.details), e.g. why a transfer was blocked.
export const errorDetails = (err) => (Array.isArray(err?.response?.data?.details) ? err.response.data.details : []);

// A fresh idempotency key: crypto.randomUUID, or 16 random bytes from the
// secure generator on browsers without it (never Math.random).
export const newKey = () => {
    if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
    const bytes = globalThis.crypto.getRandomValues(new Uint8Array(16));
    return `k-${Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')}`;
};

export const greeting = (date = new Date()) => {
    const h = date.getHours();
    if (h < 12) return 'Good morning';
    if (h < 17) return 'Good afternoon';
    return 'Good evening';
};
