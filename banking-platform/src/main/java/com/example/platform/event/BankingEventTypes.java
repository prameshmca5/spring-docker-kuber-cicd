package com.example.platform.event;

/** Canonical event-type strings — used as Kafka message keys and log tags. */
public final class BankingEventTypes {

    public static final String ACCOUNT_OPENED     = "account.opened";
    public static final String MONEY_DEBITED      = "account.debited";
    public static final String MONEY_CREDITED     = "account.credited";
    public static final String TRANSFER_COMPLETED = "account.transfer.completed";

    public static final String PAYMENT_SCHEDULED  = "payment.scheduled";
    public static final String PAYMENT_DEBITED    = "payment.debited";
    public static final String PAYMENT_SETTLED    = "payment.settled";
    public static final String PAYMENT_FAILED     = "payment.failed";
    public static final String PAYMENT_REFUNDED   = "payment.refunded";

    private BankingEventTypes() {}
}
