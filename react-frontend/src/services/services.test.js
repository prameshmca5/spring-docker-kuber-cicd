import { describe, it, expect, vi } from 'vitest';
import axios from 'axios';
import EmployeeService from './EmployeeService';
import BankingService from './BankingService';

describe('EmployeeService', () => {
    it('calls the employee endpoints', () => {
        const get = vi.spyOn(axios, 'get').mockResolvedValue({});
        const post = vi.spyOn(axios, 'post').mockResolvedValue({});
        const put = vi.spyOn(axios, 'put').mockResolvedValue({});
        const del = vi.spyOn(axios, 'delete').mockResolvedValue({});
        const emp = { firstName: 'A' };

        EmployeeService.getAllEmployees();
        EmployeeService.getEmployeeById(3);
        EmployeeService.createEmployee(emp);
        EmployeeService.updateEmployee(3, emp);
        EmployeeService.deleteEmployee(3);

        expect(get).toHaveBeenNthCalledWith(1, '/api/v1/employees');
        expect(get).toHaveBeenNthCalledWith(2, '/api/v1/employees/3');
        expect(post).toHaveBeenCalledWith('/api/v1/employees', emp);
        expect(put).toHaveBeenCalledWith('/api/v1/employees/3', emp);
        expect(del).toHaveBeenCalledWith('/api/v1/employees/3');
    });
});

describe('BankingService', () => {
    it('calls the gateway routes and returns the response body', async () => {
        const get = vi.spyOn(axios, 'get').mockResolvedValue({ data: ['ok'] });
        const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { id: 1 } });

        expect(await BankingService.getAccounts(7)).toEqual(['ok']);
        expect(get).toHaveBeenLastCalledWith('/api/v1/accounts', { params: { customerId: 7 } });
        await BankingService.getTransactions([1, 2]);
        expect(get).toHaveBeenLastCalledWith('/api/v1/transactions', { params: { accountId: '1,2' } });
        await BankingService.getCustomers();
        expect(get).toHaveBeenLastCalledWith('/api/v1/customers');
        await BankingService.getPayments();
        expect(get).toHaveBeenLastCalledWith('/api/v1/payments');
        await BankingService.getNotifications(7);
        expect(get).toHaveBeenLastCalledWith('/api/v1/notifications/7');

        expect(await BankingService.openAccount({ a: 1 })).toEqual({ id: 1 });
        expect(post).toHaveBeenLastCalledWith('/api/v1/accounts', { a: 1 });
        await BankingService.transfer({ t: 1 });
        expect(post).toHaveBeenLastCalledWith('/api/v1/accounts/transfer', { t: 1 }, undefined);
        await BankingService.createCustomer({ c: 1 });
        expect(post).toHaveBeenLastCalledWith('/api/v1/customers', { c: 1 });
        await BankingService.createPayment({ p: 1 });
        expect(post).toHaveBeenLastCalledWith('/api/v1/payments', { p: 1 });
        await BankingService.transfer({ t: 2 }, 'key-1');
        expect(post).toHaveBeenLastCalledWith('/api/v1/accounts/transfer', { t: 2 }, { headers: { 'Idempotency-Key': 'key-1' } });
        await BankingService.getTransferHistory();
        expect(get).toHaveBeenLastCalledWith('/api/v1/accounts/transfers', { params: { limit: 50 } });
        await BankingService.getReconciliation();
        expect(get).toHaveBeenLastCalledWith('/api/v1/ledger/reconciliation');
        const del = vi.spyOn(axios, 'delete').mockResolvedValue({ data: {} });
        await BankingService.getPaymentSteps(4);
        expect(get).toHaveBeenLastCalledWith('/api/v1/payments/4/steps');
        await BankingService.cancelPayment(4);
        expect(del).toHaveBeenCalledWith('/api/v1/payments/4');
    });

    it('skips the call for no accounts', async () => {
        const get = vi.spyOn(axios, 'get');
        expect(await BankingService.getTransactions([])).toEqual([]);
        expect(get).not.toHaveBeenCalled();
    });
});
