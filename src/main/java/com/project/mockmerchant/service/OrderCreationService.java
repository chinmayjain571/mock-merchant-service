package com.project.mockmerchant.service;

import com.project.mockmerchant.dto.CheckoutCodeResponse;
import com.project.mockmerchant.dto.CreateOrder;
import com.project.mockmerchant.dto.CreatedOrder;
import com.project.mockmerchant.dto.Customer;
import com.project.mockmerchant.dto.Money;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderCreationService {

    private final RestClient razorpay;

    public OrderCreationService(RestClient razorpay) {
        this.razorpay = razorpay;
    }

    // Send the order to Razorpay with a key that lets retries reuse the same order.
    public CreatedOrder createOrder(Map<String, String> form) {
        CreateOrder order = toOrderRequest(form);
        UUID requestId = requestId(form.get("requestId"));

        CreatedOrder response;
        try {
            response = razorpay.post()
                    .uri("/v1/orders")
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

    // Reuse the checkout code if it is still valid, or request a new one.
    public String checkoutCodeFor(CreatedOrder order) {
        String code = order.checkoutCode();
        Instant expiresAt = order.checkoutCodeExpiresAt();
        // Idempotent order responses can carry a missing or expired checkout code.
        if (!StringUtils.hasText(code) || (expiresAt != null && !expiresAt.isAfter(Instant.now()))) {
            return issueCheckoutCode(order.id());
        }
        return code;
    }

    // Ask Razorpay for a new checkout code for an existing order.
    private String issueCheckoutCode(UUID orderId) {

        CheckoutCodeResponse response;
        try {
            response = razorpay.post()
                    .uri("/v1/orders/{orderId}/checkout-code", orderId)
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

    // Turn the submitted form fields into the order request Razorpay expects.
    private CreateOrder toOrderRequest(Map<String, String> form) {
        if (!"INR".equals(form.get("currency"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose INR as the order currency.");
        }

        var amount = new Money(toPaise(form.get("amount")), "INR");
        String name = optional(form.get("customer.name"));
        String email = optional(form.get("customer.email"));
        String phone = optional(form.get("customer.phone"));
        var customer = name == null && email == null && phone == null
                ? null : new Customer(name, email, phone);
        String note = optional(form.get("note"));

        return new CreateOrder(amount, optional(form.get("receipt")),
                note == null ? null : Map.of("note", note), expiry(form.get("expiresAt")), customer);
    }

    // Convert the rupee amount to paise and reject invalid amounts.
    private int toPaise(String input) {
        String rupees = input == null ? "" : input.strip();
        if (!rupees.matches("(?:[0-9]+(?:\\.[0-9]{1,2})?|\\.[0-9]{1,2})")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter an amount in rupees with up to two decimal places.");
        }

        int paise;
        try {
            paise = new BigDecimal(rupees).movePointRight(2).intValueExact();
        } catch (ArithmeticException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The order amount is too large.");
        }
        if (paise < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter an amount greater than zero.");
        }
        return paise;
    }

    // Read the optional expiry date from the form.
    private LocalDateTime expiry(String input) {
        String value = optional(input);
        if (value == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid order expiry date and time.");
        }
    }

    // Use the form request ID or generate one if the form did not supply it.
    private UUID requestId(String input) {
        String value = optional(input);
        if (value == null) {
            return UUID.randomUUID();
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Open the order form and try again.");
        }
    }

    // Trim an optional field and treat blank text as missing.
    private String optional(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }
}
