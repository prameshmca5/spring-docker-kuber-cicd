import { useQuery } from '@tanstack/react-query';
import BankingService from '../services/BankingService';

export function useTransactions(accountIds = []) {
    return useQuery({
        queryKey: ['transactions', accountIds],
        queryFn: () => BankingService.getTransactions(accountIds),
        enabled: accountIds.length > 0,
    });
}
