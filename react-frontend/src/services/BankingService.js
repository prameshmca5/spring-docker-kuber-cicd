import axios from 'axios';

// Calls through the gateway (same origin: /api/...). The JWT is added by the
// axios interceptor in AuthContext. Each method resolves to response.data.
const data = (promise) => promise.then((r) => r.data);

const BankingService = {
    // account-service
    getAccounts: (customerId) => data(axios.get('/api/v1/accounts', { params: { customerId } })),
    openAccount: (request) => data(axios.post('/api/v1/accounts', request)),
    // idempotencyKey: one per transfer the user confirms, reused if the same
    // request is retried, so a retry can never move the money twice.
    transfer: (request, idempotencyKey) => data(axios.post('/api/v1/accounts/transfer', request,
        idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined)),
    getTransferHistory: (limit = 50) => data(axios.get('/api/v1/accounts/transfers', { params: { limit } })),

    // transaction-service (history of several accounts, newest first)
    getTransactions: (accountIds) => (accountIds.length === 0
        ? Promise.resolve([])
        : data(axios.get('/api/v1/transactions', { params: { accountId: accountIds.join(',') } }))),

    // customer-service
    getCustomers: () => data(axios.get('/api/v1/customers')),
    createCustomer: (request) => data(axios.post('/api/v1/customers', request)),

    // payment-service
    getPayments: () => data(axios.get('/api/v1/payments')),
    createPayment: (request) => data(axios.post('/api/v1/payments', request)),
    cancelPayment: (id) => data(axios.delete(`/api/v1/payments/${id}`)),
    getPaymentSteps: (id) => data(axios.get(`/api/v1/payments/${id}/steps`)),

    // transaction-service ledger (bank admins only)
    getReconciliation: () => data(axios.get('/api/v1/ledger/reconciliation')),

    // notification-service
    getNotifications: (customerId) => data(axios.get(`/api/v1/notifications/${customerId}`)),
};

export default BankingService;
