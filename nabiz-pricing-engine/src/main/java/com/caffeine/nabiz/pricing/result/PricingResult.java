package com.caffeine.nabiz.pricing.result;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record PricingResult(
        BigDecimal initialTotal,
        Map<Long, BigDecimal> lineTotals,
        List<AppliedAdjustment> adjustments,
        BigDecimal finalTotal
) {

    public PricingResult {
        Objects.requireNonNull(initialTotal, "initialTotal");
        Objects.requireNonNull(lineTotals, "lineTotals");
        Objects.requireNonNull(adjustments, "adjustments");
        Objects.requireNonNull(finalTotal, "finalTotal");
        lineTotals = Collections.unmodifiableMap(new LinkedHashMap<>(lineTotals));
        adjustments = List.copyOf(adjustments);
        if (initialTotal.signum() < 0 || lineTotals.values().stream().anyMatch(value -> value.signum() < 0)) {
            throw new IllegalArgumentException("Fiyatlandırma tutarları negatif olamaz");
        }
        if (finalTotal.signum() < 0) {
            throw new IllegalArgumentException("Nihai tutar negatif olamaz");
        }
    }
}
