package com.project.mockmerchant.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentStatusResponse(UUID paymentId, UUID orderId, PaymentStatus status) {
}
