package com.caffeine.nabiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

// F5 relay ayarlari. Basket-expiration ile ayni sinirlama mantigi: her run sinirli
// sayida sinirli batch isler ki tek pod tek tick'te tum backlog'u eritmeye calisip
// uzun kilit/transaction acmasin.
@ConfigurationProperties("nabiz.outbox")
public record OutboxProperties(
        int batchSize,
        int maxBatchesPerRun,
        Duration scheduleDelay,
        Duration publishTimeout) {

    public OutboxProperties {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("Outbox batch size must be positive");
        }
        if (maxBatchesPerRun <= 0) {
            throw new IllegalArgumentException("Outbox max batches per run must be positive");
        }
        if (scheduleDelay == null || scheduleDelay.isZero() || scheduleDelay.isNegative()) {
            throw new IllegalArgumentException("Outbox schedule delay must be positive");
        }
        if (publishTimeout == null || publishTimeout.isZero() || publishTimeout.isNegative()) {
            throw new IllegalArgumentException("Outbox publish timeout must be positive");
        }
    }
}
