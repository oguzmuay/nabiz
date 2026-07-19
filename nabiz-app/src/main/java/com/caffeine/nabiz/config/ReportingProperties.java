package com.caffeine.nabiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("nabiz.reporting")
public record ReportingProperties(
        int enrichmentConcurrency,
        Duration itemTimeout,
        Duration staleAfter) {

    public ReportingProperties {
        if (enrichmentConcurrency <= 0) {
            throw new IllegalArgumentException("Reporting enrichment concurrency must be positive");
        }
        if (itemTimeout == null || itemTimeout.toMillis() <= 0) {
            throw new IllegalArgumentException("Reporting item timeout must be positive");
        }
        if (staleAfter == null || staleAfter.isZero() || staleAfter.isNegative()) {
            throw new IllegalArgumentException("Reporting stale threshold must be positive");
        }
    }
}
