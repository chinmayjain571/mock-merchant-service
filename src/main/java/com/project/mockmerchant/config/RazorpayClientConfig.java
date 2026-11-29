package com.project.mockmerchant.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Configuration(proxyBeanMethods = false)
class RazorpayClientConfig {

    @Bean
    RestClient razorpayRestClient(RestClient.Builder builder,
                                  @Value("${razorpay.gateway-url}") String gatewayUrl,
                                  @Value("${razorpay.key-id}") String keyId,
                                  @Value("${razorpay.key-secret}") String keySecret) {
        return builder.baseUrl(gatewayUrl)
                .defaultRequest(request -> {
                    if (!StringUtils.hasText(keyId) || !StringUtils.hasText(keySecret)) {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                                "Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET in the merchant application's .env file.");
                    }
                    request.headers(headers -> headers.setBasicAuth(keyId, keySecret));
                })
                .build();
    }
}
