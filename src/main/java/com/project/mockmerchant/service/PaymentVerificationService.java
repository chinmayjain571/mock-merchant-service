package com.project.mockmerchant.service;

import com.project.mockmerchant.dto.PaymentResult;
import com.project.mockmerchant.dto.PaymentStatus;
import com.project.mockmerchant.dto.PaymentStatusResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class PaymentVerificationService {

    private final RestClient razorpay;

    public PaymentVerificationService(RestClient razorpay) {
        this.razorpay = razorpay;
    }

    public PaymentResult verifyPayment(UUID orderId, UUID paymentId) {
        return switch (getPaymentStatus(orderId, paymentId)) {
            case CAPTURED, SETTLED -> PaymentResult.SUCCESS;
            case FAILED, CANCELLED, AUTH_EXPIRED -> PaymentResult.FAILED;
            case CREATED, AUTHORIZING, AUTHORIZED, CAPTURING -> PaymentResult.PENDING;
            case REFUNDED -> PaymentResult.REFUNDED;
        };
    }

    private PaymentStatus getPaymentStatus(UUID orderId, UUID paymentId) {

        PaymentStatusResponse response;
        try {
            response = razorpay.get()
                    .uri("/v1/payments/{paymentId}/status?orderId={orderId}", paymentId, orderId)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(PaymentStatusResponse.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment was not found for this order.");
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not verify payment with Razorpay.");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not verify payment with Razorpay.");
        }

        if (response == null || !orderId.equals(response.orderId())
                || !paymentId.equals(response.paymentId()) || response.status() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay returned an invalid payment status.");
        }
        return response.status();
    }
}
