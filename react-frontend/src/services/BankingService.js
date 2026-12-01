import axios from 'axios';

// Calls through the gateway (same origin: /api/...). The JWT is added by the
// axios interceptor in AuthContext. Each method resolves to response.data.
const data = (promise) => promise.then((r) => r.data);

const BankingService = {
    // account-service
    getAccounts: (customerId) => data(axios.get('/api/v1/accounts', { params: { customerId } })),
    openAccount: (request) => data(axios.post('/api/v1/accounts', request)),
    transfer: (request) => data(axios.post('/api/v1/accounts/transfer', request)),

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

    // notification-service
    getNotifications: (customerId) => data(axios.get(`/api/v1/notifications/${customerId}`)),
};

export default BankingService;
