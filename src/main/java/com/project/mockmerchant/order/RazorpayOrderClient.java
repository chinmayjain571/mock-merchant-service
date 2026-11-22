package com.project.mockmerchant.order;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Component
class RazorpayOrderClient {

    private final RestClient client;
    private final String keyId;
    private final String keySecret;

    RazorpayOrderClient(RestClient.Builder builder,
                        @Value("${razorpay.gateway-url}") String gatewayUrl,
                        @Value("${razorpay.key-id}") String keyId,
                        @Value("${razorpay.key-secret}") String keySecret) {
        this.client = builder.baseUrl(gatewayUrl).build();
        this.keyId = keyId;
        this.keySecret = keySecret;
    }

    CreatedOrder createOrder(CreateOrder order, UUID requestId) {
        requireCredentials();

        CreatedOrder response;
        try {
            response = client.post()
                    .uri("/v1/orders")
                    .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                    .header("X-Idempotency-Key", "merchant-order-" + requestId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(order)
                    .retrieve()
                    .body(CreatedOrder.class);
        } catch (RestClientResponseException ex) {
            throw switch (ex.getStatusCode().value()) {
                case 400, 422 -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Razorpay rejected the order details. Check the form and try again.");
                case 401, 403 -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "The gateway rejected the Basic Auth credentials. Check the merchant application's .env file.");
                case 409 -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "This order request conflicts with an existing order. Check the receipt before retrying.");
                case 429 -> new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "The gateway rate limit was reached. Wait a moment and try again.");
                default -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "The gateway could not create the order.");
            };
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Could not complete the order request. Check that the Razorpay gateway is running.");
        }

        if (response == null || response.id() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The gateway did not return an order ID.");
        }
        return response;
    }

    String issueCheckoutCode(UUID orderId) {
        requireCredentials();

        CheckoutCodeResponse response;
        try {
            response = client.post()
                    .uri("/v1/orders/{orderId}/checkout-code", orderId)
                    .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(CheckoutCodeResponse.class);
        } catch (RestClientResponseException ex) {
            throw switch (ex.getStatusCode().value()) {
                case 404 -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "The gateway could not find the order for checkout.");
                case 400, 409, 410, 422 -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "The order is no longer eligible for checkout.");
                case 429 -> new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "The gateway rate limit was reached.");
                default -> new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "The gateway could not issue a checkout code.");
            };
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Could not request a checkout code. Check that the Razorpay gateway is running.");
        }

        if (response == null || !StringUtils.hasText(response.checkoutCode())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The gateway did not return a checkout code.");
        }
        return response.checkoutCode();
    }

    private void requireCredentials() {
        if (!StringUtils.hasText(keyId) || !StringUtils.hasText(keySecret)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET in the merchant application's .env file.");
        }
    }

    record CreateOrder(Money amount, String receipt, Map<String, String> notes,
                       LocalDateTime expiresAt, Customer customer) {}

    record Money(int amountUnits, String currency) {}

    record Customer(String name, String email, String phone) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CreatedOrder(UUID id, String checkoutCode, Instant checkoutCodeExpiresAt) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record CheckoutCodeResponse(String checkoutCode) {}
}
