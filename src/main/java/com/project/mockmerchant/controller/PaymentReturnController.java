package com.project.mockmerchant.controller;

import com.project.mockmerchant.dto.Money;
import com.project.mockmerchant.dto.ResultView;
import com.project.mockmerchant.service.PaymentVerificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Controller
class PaymentReturnController {

    private final PaymentVerificationService paymentVerificationService;
    private final MerchantPage merchantPage;

    PaymentReturnController(PaymentVerificationService paymentVerificationService,
                            MerchantPage merchantPage) {
        this.paymentVerificationService = paymentVerificationService;
        this.merchantPage = merchantPage;
    }

    // Check that the order belongs to this session, then verify the payment with Razorpay.
    @PostMapping(path = "/payments/return", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<String> paymentReturn(@RequestParam UUID orderId, @RequestParam UUID paymentId,
                                         HttpServletRequest request) {
        Money amount = OrderSession.require(request, orderId);

        ResultView view;
        try {
            view = switch (paymentVerificationService.verifyPayment(orderId, paymentId)) {
                case SUCCESS -> ResultView.SUCCESS;
                case FAILED -> ResultView.FAILED;
                case PENDING -> ResultView.PENDING;
                case REFUNDED -> ResultView.REFUNDED;
            };
        } catch (ResponseStatusException ex) {
            boolean retry = ex.getStatusCode().is5xxServerError() || ex.getStatusCode().value() == 429;
            return page(ex.getStatusCode(), ResultView.UNAVAILABLE, orderId, paymentId, retry, amount);
        }
        return page(HttpStatus.OK, view, orderId, paymentId, view == ResultView.PENDING, amount);
    }

    private ResponseEntity<String> page(HttpStatusCode status, ResultView view, UUID orderId, UUID paymentId,
                                        boolean retry, Money amount) {
        Map<String, Object> result = new HashMap<>(Map.of("kind", "payment", "title", view.title(),
                "message", view.message(), "status", view.name(), "orderId", orderId,
                "paymentId", paymentId, "retry", retry));
        if (amount != null) {
            result.put("amountPaise", amount.amountUnits());
            result.put("currency", amount.currency());
        }
        return merchantPage.render(status, result);
    }
}
