package com.project.mockmerchant.order;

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
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

@Controller
class OrderController {

    private final RazorpayOrderClient razorpay;
    private final String checkoutUrl;

    OrderController(RazorpayOrderClient razorpay, @Value("${razorpay.checkout-url}") String checkoutUrl) {
        this.razorpay = razorpay;
        this.checkoutUrl = checkoutUrl;
    }

    @PostMapping(path = "/orders", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<String> createOrder(@RequestParam Map<String, String> form) {
        RazorpayOrderClient.CreatedOrder order;
        try {
            order = razorpay.createOrder(toOrderRequest(form), requestId(form.get("requestId")));
        } catch (ResponseStatusException ex) {
            return page(ex.getStatusCode(), "Could not confirm order creation", ex.getReason(), "Back to order form");
        }

        UUID orderId = order.id();
        if (!StringUtils.hasText(checkoutUrl)) {
            return page(HttpStatus.CREATED, "Order created", "Razorpay order ID: " + orderId, "Create another order");
        }

        String checkoutCode = order.checkoutCode();
        Instant checkoutCodeExpiresAt = order.checkoutCodeExpiresAt();
        // An older idempotent response can lack a code or carry an expired one.
        if (!StringUtils.hasText(checkoutCode)
                || (checkoutCodeExpiresAt != null && !checkoutCodeExpiresAt.isAfter(Instant.now()))) {
            try {
                checkoutCode = razorpay.issueCheckoutCode(orderId);
            } catch (ResponseStatusException ex) {
                return page(ex.getStatusCode(), "Order created, but checkout could not open",
                        "Razorpay order ID: " + orderId + ". " + ex.getReason(), "Back to order form");
            }
        }

        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .cacheControl(CacheControl.noStore())
                .location(checkoutRedirect(orderId, checkoutCode))
                .build();
    }

    private URI checkoutRedirect(UUID orderId, String checkoutCode) {
        var redirect = UriComponentsBuilder.fromUriString(checkoutUrl);
        var path = redirect.build().getPathSegments();
        if (path.isEmpty() || !"checkout".equals(path.getLast())) {
            redirect.pathSegment("checkout");
        }
        return redirect.pathSegment(orderId.toString())
                .fragment("code={checkoutCode}")
                .encode()
                .buildAndExpand(checkoutCode)
                .toUri();
    }

    private RazorpayOrderClient.CreateOrder toOrderRequest(Map<String, String> form) {
        if (!"INR".equals(form.get("currency"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose INR as the order currency.");
        }

        var amount = new RazorpayOrderClient.Money(toPaise(form.get("amount")), "INR");
        String name = optional(form.get("customer.name"));
        String email = optional(form.get("customer.email"));
        String phone = optional(form.get("customer.phone"));
        var customer = name == null && email == null && phone == null
                ? null : new RazorpayOrderClient.Customer(name, email, phone);
        String note = optional(form.get("note"));

        return new RazorpayOrderClient.CreateOrder(amount, optional(form.get("receipt")),
                note == null ? null : Map.of("note", note), expiry(form.get("expiresAt")), customer);
    }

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

    private String optional(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    private ResponseEntity<String> page(HttpStatusCode status, String title, String message, String action) {
        String html = """
                <!doctype html>
                <html lang="en">
                  <head>
                    <meta charset="utf-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <title>%s | Demo Store</title>
                    <style>
                      body { margin: 0; padding: 2rem 1rem; background: #f7f8fc; color: #182031; font: 16px system-ui, sans-serif; }
                      main { box-sizing: border-box; max-width: 36rem; margin: 4rem auto; padding: 2rem; background: white; border: 1px solid #e0e4ed; border-radius: 1rem; }
                      h1 { margin-top: 0; }
                      p { overflow-wrap: anywhere; }
                      a { display: inline-block; margin-top: 1rem; color: #243ea7; font-weight: 600; }
                    </style>
                  </head>
                  <body>
                    <main>
                      <h1>%s</h1>
                      <p>%s</p>
                      <a href="/">%s</a>
                    </main>
                  </body>
                </html>
                """.formatted(title, title, HtmlUtils.htmlEscape(message), action);
        return ResponseEntity.status(status).contentType(MediaType.TEXT_HTML).body(html);
    }
}
