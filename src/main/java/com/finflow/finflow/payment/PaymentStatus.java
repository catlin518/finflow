package com.finflow.finflow.payment;

public enum PaymentStatus {
    PENDING,
    PENDING_FRAUD_REVIEW,
    APPROVED,
    REJECTED,
    CANCELLED
}
