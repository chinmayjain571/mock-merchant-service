package com.project.mockmerchant.dto;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;

public record Notice(CompletableFuture<ResultView> result, Instant expiresAt) {
}
