package com.project.mockmerchant.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CheckoutCodeResponse(String checkoutCode) {
}
