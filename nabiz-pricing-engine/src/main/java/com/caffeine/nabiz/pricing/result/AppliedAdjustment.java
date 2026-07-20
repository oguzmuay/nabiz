package com.caffeine.nabiz.pricing.result;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Uygulanan bir kuralın hedefini ve işaretli parasal etkisini taşır.
 */
public record AppliedAdjustment(
        String ruleName,
        AdjustmentScope scope,
        Long lineId,
        BigDecimal amount,
        BigDecimal resultingAmount
) {

    public AppliedAdjustment {
        if (ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("Kural adı boş olamaz");
        }
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(resultingAmount, "resultingAmount");
        if ((scope == AdjustmentScope.LINE) != (lineId != null)) {
            throw new IllegalArgumentException("Kalem adjustment'ı lineId taşımalı, sepet adjustment'ı taşımamalıdır");
        }
        if (amount.signum() > 0) {
            throw new IllegalArgumentException("İndirim adjustment tutarı pozitif olamaz");
        }
        if (resultingAmount.signum() < 0) {
            throw new IllegalArgumentException("Ara tutar negatif olamaz");
        }
    }
}
