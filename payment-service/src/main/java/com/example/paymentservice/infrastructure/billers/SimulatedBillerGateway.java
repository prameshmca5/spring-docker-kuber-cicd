package com.example.paymentservice.infrastructure.billers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stands in for real billers. Each biller accepts amounts up to its limit;
 * billers listed in payments.billers.offline (e.g. PAYMENTS_BILLERS_OFFLINE=gas)
 * are unreachable, so a payment to them is retried and then refunded: the
 * saga's compensation path.
 */
@Component
public class SimulatedBillerGateway implements BillerGateway {
    static final Map<String, BigDecimal> LIMITS = Map.of(
            "electricity", new BigDecimal("50000"), "mobile", new BigDecimal("5000"), "broadband", new BigDecimal("10000"),
            "water", new BigDecimal("20000"), "gas", new BigDecimal("20000"), "insurance", new BigDecimal("200000"));
    static final BigDecimal DEFAULT_LIMIT = new BigDecimal("100000");
    private final Set<String> offline;

    public SimulatedBillerGateway(@Value("${payments.billers.offline:}") Set<String> offline) {
        this.offline = offline;
    }

    @Override
    public String settle(String billerId, BigDecimal amount, String reference) throws Rejected, Unavailable {
        String biller = billerId == null ? "" : billerId.toLowerCase(Locale.ROOT);
        if (offline.contains(biller)) {
            throw new Unavailable("Biller " + biller + " is not reachable");
        }
        BigDecimal limit = LIMITS.getOrDefault(biller, DEFAULT_LIMIT);
        if (amount.compareTo(limit) > 0) {
            throw new Rejected("The biller accepts at most " + limit.toPlainString() + " per payment");
        }
        return "BILL-" + UUID.nameUUIDFromBytes(reference.getBytes()).toString().substring(0, 13).toUpperCase(Locale.ROOT);
    }
}
