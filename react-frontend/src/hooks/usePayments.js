import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import BankingService from '../services/BankingService';

export const PAYMENTS_KEY = ['payments'];

export function usePayments() {
    return useQuery({
        queryKey: PAYMENTS_KEY,
        queryFn: () => BankingService.getPayments(),
    });
}

export function useCreatePayment() {
    const qc = useQueryClient();
    return useMutation({
        mutationFn: (request) => BankingService.createPayment(request),
        onSuccess: () => qc.invalidateQueries({ queryKey: PAYMENTS_KEY }),
    });
}

export function useCancelPayment() {
    const qc = useQueryClient();
    return useMutation({
        mutationFn: (id) => BankingService.cancelPayment(id),
        onSuccess: () => qc.invalidateQueries({ queryKey: PAYMENTS_KEY }),
    });
}

export function usePaymentSteps(paymentId) {
    return useQuery({
        queryKey: ['paymentSteps', paymentId],
        queryFn: () => BankingService.getPaymentSteps(paymentId),
        enabled: paymentId != null,
    });
}
