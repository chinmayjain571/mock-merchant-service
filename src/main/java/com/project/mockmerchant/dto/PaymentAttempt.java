package com.project.mockmerchant.dto;

import java.util.UUID;

public record PaymentAttempt(UUID orderId, UUID paymentId) {
}
