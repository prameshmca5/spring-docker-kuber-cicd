import { useQuery } from '@tanstack/react-query';
import BankingService from '../services/BankingService';

export function useNotifications(customerId, options = {}) {
    return useQuery({
        queryKey: ['notifications', customerId],
        queryFn: () => BankingService.getNotifications(customerId),
        enabled: customerId != null,
        refetchInterval: options.refetchInterval ?? false,
        ...options,
    });
}
