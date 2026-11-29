package com.project.mockmerchant.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
class WebhookSignatureVerifier {

    private static final String ALGORITHM = "HmacSHA256";
    private final SecretKeySpec signingKey;

    WebhookSignatureVerifier(@Value("${razorpay.webhook.secret}") String secret) {
        this.signingKey = secret.isBlank() ? null
                : new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    // Verify the hex signature against the raw body with the merchant's webhook secret.
    void verify(byte[] body, String signature) {
        if (signingKey == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Webhook secret is not configured.");
        }
        if (signature == null || signature.length() != 64) {
            throw invalidSignature();
        }

        byte[] supplied;
        try {
            supplied = HexFormat.of().parseHex(signature);
        } catch (IllegalArgumentException ex) {
            throw invalidSignature();
        }

        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(signingKey);
            if (!MessageDigest.isEqual(mac.doFinal(body), supplied)) {
                throw invalidSignature();
            }
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not initialize webhook signature verification", ex);
        }
    }

    private static ResponseStatusException invalidSignature() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature.");
    }
}
