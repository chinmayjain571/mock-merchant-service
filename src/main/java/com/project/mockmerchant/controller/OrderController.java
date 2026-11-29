package com.project.mockmerchant.controller;

import com.project.mockmerchant.dto.CreatedOrder;
import com.project.mockmerchant.service.OrderCreationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@Controller
class OrderController {

    private final OrderCreationService orderCreationService;
    private final String checkoutUrl;
    private final MerchantPage merchantPage;

    OrderController(OrderCreationService orderCreationService,
                    @Value("${razorpay.checkout-url}") String checkoutUrl,
                    MerchantPage merchantPage) {
        this.orderCreationService = orderCreationService;
        this.checkoutUrl = checkoutUrl;
        this.merchantPage = merchantPage;
    }

    @PostMapping(path = "/orders", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<String> createOrder(@RequestParam Map<String, String> form, HttpServletRequest request) {
        CreatedOrder order;
        try {
            order = orderCreationService.createOrder(form);
        } catch (ResponseStatusException ex) {
            return page(ex.getStatusCode(), "Could not confirm order creation", ex.getReason(), "Back to order form");
        }

        UUID orderId = order.id();
        OrderSession.remember(request, orderId, order.amount());
        if (!StringUtils.hasText(checkoutUrl)) {
            return page(HttpStatus.CREATED, "Order created", "Razorpay order ID: " + orderId, "Create another order");
        }

        String checkoutCode;
        try {
            checkoutCode = orderCreationService.checkoutCodeFor(order);
        } catch (ResponseStatusException ex) {
            return page(ex.getStatusCode(), "Order created, but checkout could not open",
                    "Razorpay order ID: " + orderId + ". " + ex.getReason(), "Back to order form");
        }

        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .cacheControl(CacheControl.noStore())
                .location(checkoutRedirect(orderId, checkoutCode))
                .build();
    }

    // Build the URL that opens this order in Checkout.
    private URI checkoutRedirect(UUID orderId, String checkoutCode) {
        var redirect = UriComponentsBuilder.fromUriString(checkoutUrl);
        var path = redirect.build().getPathSegments();
        if (path.isEmpty() || !"checkout".equals(path.getLast())) {
            redirect.pathSegment("checkout");
        }
        return redirect.pathSegment(orderId.toString())
                .fragment("code={checkoutCode}&demoMerchantReturn=1")
                .encode()
                .buildAndExpand(checkoutCode)
                .toUri();
    }

    private ResponseEntity<String> page(HttpStatusCode status, String title, String message, String action) {
        return merchantPage.render(status, Map.of("kind", "order", "title", title,
                "message", message == null ? "Order status is unavailable." : message,
                "action", action, "created", status.is2xxSuccessful()));
    }
}
