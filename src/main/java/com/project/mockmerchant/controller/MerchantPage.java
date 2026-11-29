package com.project.mockmerchant.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Component
class MerchantPage {

    private static final String RESULT_MARKER = "<!-- MERCHANT_RESULT -->";
    private final String indexHtml;
    private final ObjectMapper objectMapper;

    MerchantPage(@Value("classpath:static/index.html") Resource index, ObjectMapper objectMapper) throws IOException {
        this.indexHtml = index.getContentAsString(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    ResponseEntity<String> render(HttpStatusCode status, Map<String, ?> result) {
        // Escape HTML delimiters so untrusted text cannot close the JSON script element.
        String json = objectMapper.writeValueAsString(result).replace("<", "\\u003c");
        String data = "<script type=\"application/json\" id=\"merchantResult\">" + json + "</script>";
        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.TEXT_HTML)
                .body(indexHtml.replace(RESULT_MARKER, data));
    }
}
