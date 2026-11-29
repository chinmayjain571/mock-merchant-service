package com.project.mockmerchant.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CreatedOrder(UUID id, String checkoutCode, Instant checkoutCodeExpiresAt, Money amount) {
}
