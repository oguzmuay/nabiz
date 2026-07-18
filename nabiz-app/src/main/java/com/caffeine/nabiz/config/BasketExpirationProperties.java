package com.caffeine.nabiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("nabiz.basket-expiration")
public record BasketExpirationProperties(
        Duration timeout,
        int batchSize,
        int maxBatchesPerRun,
        Duration scheduleDelay) {

    public BasketExpirationProperties {
        if (timeout == null || timeout.toSeconds() <= 0
                || timeout.toSeconds() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Basket expiration timeout must be at least one second");
        }
        if (batchSize <= 0) {
            throw new IllegalArgumentException("Basket expiration batch size must be positive");
        }
        if (maxBatchesPerRun <= 0) {
            throw new IllegalArgumentException("Basket expiration max batches per run must be positive");
        }
        if (scheduleDelay == null || scheduleDelay.isZero() || scheduleDelay.isNegative()) {
            throw new IllegalArgumentException("Basket expiration schedule delay must be positive");
        }
    }

    public int timeoutSeconds() {
        return Math.toIntExact(timeout.toSeconds());
    }
}
