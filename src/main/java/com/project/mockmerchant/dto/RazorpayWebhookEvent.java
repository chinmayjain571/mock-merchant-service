package com.project.mockmerchant.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RazorpayWebhookEvent(String event, JsonNode payload) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PaymentUpdate(UUID orderId, UUID paymentId, PaymentStatus paymentStatus) {
    }
}
