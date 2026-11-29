package com.project.mockmerchant.service;

import com.project.mockmerchant.dto.RazorpayWebhookEvent;
import com.project.mockmerchant.dto.RazorpayWebhookEvent.PaymentUpdate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class RazorpayWebhookService {

    private static final String PAYMENT_STATUS_CHANGED = "PAYMENT_STATUS_CHANGED";

    private final WebhookSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;
    private final PaymentWebhookNotices notices;

    RazorpayWebhookService(WebhookSignatureVerifier signatureVerifier, ObjectMapper objectMapper,
                           PaymentWebhookNotices notices) {
        this.signatureVerifier = signatureVerifier;
        this.objectMapper = objectMapper;
        this.notices = notices;
    }

    public void receive(byte[] body, String signature) {
        signatureVerifier.verify(body, signature);

        PaymentUpdate update;
        try {
            var event = objectMapper.readValue(body, RazorpayWebhookEvent.class);
            if (event == null || event.event() == null || event.event().isBlank()) {
                throw invalidEvent();
            }
            if (!PAYMENT_STATUS_CHANGED.equals(event.event())) {
                return;
            }
            if (event.payload() == null || !event.payload().isObject()) {
                throw invalidEvent();
            }
            update = objectMapper.treeToValue(event.payload(), PaymentUpdate.class);
        } catch (JacksonException ex) {
            throw invalidEvent();
        }

        if (update.orderId() == null || update.paymentId() == null || update.paymentStatus() == null) {
            throw invalidEvent();
        }
        notices.publish(update);
    }

    private static ResponseStatusException invalidEvent() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay webhook event.");
    }
}
