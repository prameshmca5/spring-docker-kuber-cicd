package com.example.accountservice.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Limits and fraud rules for a transfer. Pure domain logic (no Spring, no
 * database): the application layer gathers the facts, this decides. Returns
 * every reason the transfer is refused; empty means allowed.
 */
public final class TransferRules {
    /** A first transfer to someone you've never paid is capped at this. */
    public static final BigDecimal NEW_PAYEE_LIMIT = new BigDecimal("50000");
    /** Repeats below this amount are not suspicious (e.g. small top-ups). */
    public static final BigDecimal RAPID_REPEAT_MIN_AMOUNT = new BigDecimal("1000");
    public static final int RAPID_REPEAT_MAX = 3;
    public static final int RAPID_REPEAT_MINUTES = 10;
    public static final BigDecimal UNUSUAL_FACTOR = new BigDecimal("5");
    public static final BigDecimal UNUSUAL_MIN_AMOUNT = new BigDecimal("25000");
    public static final int UNUSUAL_MIN_HISTORY = 5;

    /** What the rules need to know about one transfer. */
    public record Facts(AccountType type, BigDecimal amount, BigDecimal sentToday, boolean newPayee,
                        int recentToSamePayee, BigDecimal averageAmount, int historySize) {
    }

    private TransferRules() {
    }

    public static List<String> evaluate(Facts f) {
        List<String> reasons = new ArrayList<>();
        if (f.amount().compareTo(f.type().perTransferLimit()) > 0) {
            reasons.add("Amount exceeds the " + f.type().name().toLowerCase(Locale.ROOT) + " account per-transfer limit of "
                    + inr(f.type().perTransferLimit()));
        }
        if (f.sentToday().add(f.amount()).compareTo(f.type().dailyLimit()) > 0) {
            reasons.add("Daily limit of " + inr(f.type().dailyLimit()) + " would be exceeded (" + inr(f.sentToday())
                    + " already sent today)");
        }
        if (f.newPayee() && f.amount().compareTo(NEW_PAYEE_LIMIT) > 0) {
            reasons.add("A first transfer to a new payee is limited to " + inr(NEW_PAYEE_LIMIT));
        }
        if (f.amount().compareTo(RAPID_REPEAT_MIN_AMOUNT) >= 0 && f.recentToSamePayee() >= RAPID_REPEAT_MAX) {
            reasons.add("Too many transfers to this payee in " + RAPID_REPEAT_MINUTES + " minutes");
        }
        if (f.historySize() >= UNUSUAL_MIN_HISTORY && f.averageAmount() != null
                && f.amount().compareTo(UNUSUAL_MIN_AMOUNT) > 0
                && f.amount().compareTo(f.averageAmount().multiply(UNUSUAL_FACTOR)) > 0) {
            reasons.add("Unusually large compared with your recent transfers (average "
                    + inr(f.averageAmount().setScale(0, RoundingMode.HALF_UP)) + ")");
        }
        return reasons;
    }

    /** Rupees with Indian digit grouping (₹1,00,000; ₹12.50), like the website shows them. */
    static String inr(BigDecimal amount) {
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        String whole = value.toBigInteger().abs().toString();
        StringBuilder grouped = new StringBuilder();
        if (whole.length() > 3) {
            String head = whole.substring(0, whole.length() - 3);
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) {
                    grouped.append(',');
                }
                grouped.append(head.charAt(i));
            }
            grouped.append(',').append(whole.substring(whole.length() - 3));
        } else {
            grouped.append(whole);
        }
        String cents = value.remainder(BigDecimal.ONE).abs().movePointRight(2).toBigInteger().toString();
        return (value.signum() < 0 ? "-₹" : "₹") + grouped + (cents.equals("0") ? "" : "." + (cents.length() == 1 ? "0" + cents : cents));
    }
}
