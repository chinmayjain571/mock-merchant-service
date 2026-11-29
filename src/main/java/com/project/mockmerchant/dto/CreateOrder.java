package com.project.mockmerchant.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record CreateOrder(
        Money amount,
        String receipt,
        Map<String, String> notes,
        LocalDateTime expiresAt,
        Customer customer
) {
}
