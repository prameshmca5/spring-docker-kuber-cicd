import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import EmployeeForm from './EmployeeForm';
import EmployeeService from '../services/EmployeeService';

const fill = async (user) => {
    await user.type(screen.getByPlaceholderText('Jane'), 'Jane');
    await user.type(screen.getByPlaceholderText('Doe'), 'Doe');
    await user.type(screen.getByPlaceholderText('jane.doe@example.com'), 'jane@example.com');
    await user.type(screen.getByPlaceholderText('Engineering'), 'QA');
    await user.click(screen.getByRole('button', { name: 'Save Employee' }));
};

describe('EmployeeForm', () => {
    it('creates the employee, resets the form and notifies the parent', async () => {
        const create = vi.spyOn(EmployeeService, 'createEmployee').mockResolvedValue({});
        const onAdded = vi.fn();
        render(<EmployeeForm onEmployeeAdded={onAdded} />);
        await fill(userEvent.setup());
        expect(create).toHaveBeenCalledWith({ firstName: 'Jane', lastName: 'Doe', email: 'jane@example.com', department: 'QA' });
        expect(onAdded).toHaveBeenCalled();
        expect(screen.getByPlaceholderText('Jane')).toHaveValue('');
    });

    it('shows the server message on failure', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.spyOn(EmployeeService, 'createEmployee').mockRejectedValue({ response: { data: { message: 'Email exists' } } });
        const onAdded = vi.fn();
        render(<EmployeeForm onEmployeeAdded={onAdded} />);
        await fill(userEvent.setup());
        expect(await screen.findByText('Email exists')).toBeInTheDocument();
        expect(onAdded).not.toHaveBeenCalled();
    });

    it('falls back to a generic message', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.spyOn(EmployeeService, 'createEmployee').mockRejectedValue(new Error('x'));
        render(<EmployeeForm onEmployeeAdded={vi.fn()} />);
        await fill(userEvent.setup());
        expect(await screen.findByText('Failed to create employee.')).toBeInTheDocument();
    });
});
