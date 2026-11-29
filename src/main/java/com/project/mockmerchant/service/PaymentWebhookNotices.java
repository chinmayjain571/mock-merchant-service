package com.project.mockmerchant.service;

import com.project.mockmerchant.dto.Notice;
import com.project.mockmerchant.dto.PaymentAttempt;
import com.project.mockmerchant.dto.RazorpayWebhookEvent.PaymentUpdate;
import com.project.mockmerchant.dto.ResultView;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
public class PaymentWebhookNotices {

    private static final int MAX_NOTICES = 256;
    private static final Duration NOTICE_TTL = Duration.ofMinutes(2);
    private final LinkedHashMap<PaymentAttempt, Notice> notices = new LinkedHashMap<>();

    public CompletableFuture<ResultView> await(UUID orderId, UUID paymentId) {
        return noticeFor(new PaymentAttempt(orderId, paymentId)).result();
    }

    public void publish(PaymentUpdate payment) {
        ResultView result = switch (payment.paymentStatus()) {
            case CAPTURED, SETTLED -> ResultView.SUCCESS;
            case FAILED, CANCELLED, AUTH_EXPIRED -> ResultView.FAILED;
            case REFUNDED -> ResultView.REFUNDED;
            default -> null;
        };
        if (result != null) {
            // Completing the same notice again has no effect on webhook retries.
            await(payment.orderId(), payment.paymentId()).complete(result);
        }
    }

    private synchronized Notice noticeFor(PaymentAttempt attempt) {
        Instant now = Instant.now();
        notices.values().removeIf(notice -> !notice.expiresAt().isAfter(now));
        Notice notice = notices.get(attempt);
        if (notice != null) {
            return notice;
        }
        if (notices.size() == MAX_NOTICES) {
            notices.pollFirstEntry();
        }
        notice = new Notice(new CompletableFuture<>(), now.plus(NOTICE_TTL));
        notices.put(attempt, notice);
        return notice;
    }
}
