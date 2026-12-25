package com.designgen.billing.model;

public enum TransactionType {
    SPEND,
    REFUND,
    PURCHASE,
    GRANT,
    SUBSCRIPTION_GRANT,
    /** Unused subscription credits burned at period end. */
    EXPIRE,
    /** Credits taken back after a provider refund. */
    CLAWBACK
}