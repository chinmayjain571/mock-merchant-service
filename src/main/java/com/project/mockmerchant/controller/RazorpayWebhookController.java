package com.project.mockmerchant.controller;

import com.project.mockmerchant.dto.ResultView;
import com.project.mockmerchant.service.PaymentWebhookNotices;
import com.project.mockmerchant.service.RazorpayWebhookService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;

import java.util.UUID;

@RestController
class RazorpayWebhookController {

    private final RazorpayWebhookService webhookService;
    private final String signatureHeader;
    private final PaymentWebhookNotices notices;

    RazorpayWebhookController(RazorpayWebhookService webhookService, PaymentWebhookNotices notices,
                             @Value("${razorpay.webhook.signature-header}") String signatureHeader) {
        this.webhookService = webhookService;
        this.notices = notices;
        this.signatureHeader = signatureHeader;
    }

    // Wait briefly for a signed update for this browser session’s payment attempt.
    @GetMapping("/payments/webhook-notice")
    DeferredResult<ResponseEntity<ResultView>> notice(@RequestParam UUID orderId, @RequestParam UUID paymentId,
                                                      HttpServletRequest request) {
        OrderSession.require(request, orderId);
        var response = new DeferredResult<ResponseEntity<ResultView>>(30_000L,
                ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build());
        var subscription = notices.await(orderId, paymentId).thenAccept(result ->
                response.setResult(ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result)));
        response.onCompletion(() -> subscription.cancel(false));
        return response;
    }

    // Pass the original request bytes to the verifier before parsing the event.
    @PostMapping(path = "/webhooks/razorpay", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> receive(@RequestBody byte[] body, HttpServletRequest request) {
        webhookService.receive(body, request.getHeader(signatureHeader));
        return ResponseEntity.ok().build();
    }
}
