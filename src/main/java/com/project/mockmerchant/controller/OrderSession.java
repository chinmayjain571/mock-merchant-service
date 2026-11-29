package com.project.mockmerchant.controller;

import com.project.mockmerchant.dto.Money;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

final class OrderSession {

    private static final String ORDER_SESSION_KEY = "merchant-order:";

    private OrderSession() {}

    // Remember which orders this browser can access when it returns from Checkout.
    static void remember(HttpServletRequest request, UUID orderId, Money amount) {
        request.getSession().setAttribute(ORDER_SESSION_KEY + orderId, amount == null ? Boolean.TRUE : amount);
    }

    static Money require(HttpServletRequest request, UUID orderId) {
        HttpSession session = request.getSession(false);
        Object order = session == null ? null : session.getAttribute(ORDER_SESSION_KEY + orderId);
        if (order instanceof Money amount) {
            return amount;
        }
        if (!Boolean.TRUE.equals(order)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This order is not available in your store session.");
        }
        return null;
    }
}
