package com.project.mockmerchant.dto;

public enum PaymentStatus {
    CREATED,
    AUTHORIZING,
    AUTHORIZED,
    CAPTURING,
    CAPTURED,
    SETTLED,
    FAILED,
    CANCELLED,
    AUTH_EXPIRED,
    REFUNDED
}
