import { describe, it, expect, vi } from 'vitest';
import axios from 'axios';
import EmployeeService from './EmployeeService';
import NotificationService from './NotificationService';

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

describe('NotificationService', () => {
    it('sends the stored token', () => {
        localStorage.setItem('token', 'abc');
        const get = vi.spyOn(axios, 'get').mockResolvedValue({});
        NotificationService.getNotifications(7);
        expect(get).toHaveBeenCalledWith('/api/v1/notifications/7', { headers: { Authorization: 'Bearer abc' } });
    });
});
