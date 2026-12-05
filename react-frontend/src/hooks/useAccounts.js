import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import BankingService from '../services/BankingService';

export const ACCOUNTS_KEY = ['accounts'];

export function useAccounts(customerId) {
    return useQuery({
        queryKey: customerId ? ['accounts', customerId] : ACCOUNTS_KEY,
        queryFn: () => BankingService.getAccounts(customerId),
    });
}

export function useOpenAccount() {
    const qc = useQueryClient();
    return useMutation({
        mutationFn: (request) => BankingService.openAccount(request),
        onSuccess: () => qc.invalidateQueries({ queryKey: ACCOUNTS_KEY }),
    });
}

export function useTransfer() {
    const qc = useQueryClient();
    return useMutation({
        mutationFn: ({ request, idempotencyKey }) =>
            BankingService.transfer(request, idempotencyKey),
        onSuccess: () => qc.invalidateQueries({ queryKey: ACCOUNTS_KEY }),
    });
}

export function useTransferHistory(limit = 50) {
    return useQuery({
        queryKey: ['transferHistory', limit],
        queryFn: () => BankingService.getTransferHistory(limit),
    });
}
