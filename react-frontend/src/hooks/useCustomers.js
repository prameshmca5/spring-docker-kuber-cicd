import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import BankingService from '../services/BankingService';

export const CUSTOMERS_KEY = ['customers'];

export function useCustomers() {
    return useQuery({
        queryKey: CUSTOMERS_KEY,
        queryFn: () => BankingService.getCustomers(),
    });
}

export function useCreateCustomer() {
    const qc = useQueryClient();
    return useMutation({
        mutationFn: (request) => BankingService.createCustomer(request),
        onSuccess: () => qc.invalidateQueries({ queryKey: CUSTOMERS_KEY }),
    });
}
