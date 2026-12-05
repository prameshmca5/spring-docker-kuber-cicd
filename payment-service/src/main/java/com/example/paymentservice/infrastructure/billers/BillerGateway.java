package com.example.paymentservice.infrastructure.billers;

import java.math.BigDecimal;

/** Port to the billers (electricity board, telecom, ...): settles a payment with them. */
public interface BillerGateway {

    /** Returns the biller's confirmation id. */
    String settle(String billerId, BigDecimal amount, String reference) throws Rejected, Unavailable;

    /** The biller refused this payment for good (e.g. above its limit): compensate. */
    class Rejected extends Exception {
        public Rejected(String reason) { super(reason); }
    }

    /** The biller can't be reached right now: retry later. */
    class Unavailable extends Exception {
        public Unavailable(String reason) { super(reason); }
    }
}
