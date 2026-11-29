package com.project.mockmerchant.dto;

public enum ResultView {
    SUCCESS("Payment successful", "Demo Store has confirmed your payment."),
    FAILED("Payment failed", "This payment attempt could not be completed."),
    PENDING("Payment is still processing", "Check again in a moment for the latest status."),
    REFUNDED("Payment refunded", "This payment has been refunded."),
    UNAVAILABLE("Unable to verify payment", "Demo Store could not confirm the result.");

    private final String title;
    private final String message;

    ResultView(String title, String message) {
        this.title = title;
        this.message = message;
    }

    public String title() {
        return title;
    }

    public String message() {
        return message;
    }
}
