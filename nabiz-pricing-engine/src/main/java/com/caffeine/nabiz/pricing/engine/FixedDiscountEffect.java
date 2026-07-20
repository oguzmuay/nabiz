package com.caffeine.nabiz.pricing.engine;

import java.math.BigDecimal;
import java.util.Objects;

record FixedDiscountEffect(BigDecimal amount) implements PricingEffect {

    public FixedDiscountEffect {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("Sabit indirim negatif olamaz");
        }
    }

    @Override
    public BigDecimal apply(BigDecimal runningAmount) {
        Objects.requireNonNull(runningAmount, "runningAmount");
        if (runningAmount.signum() < 0) {
            throw new IllegalArgumentException("Ara tutar negatif olamaz");
        }
        return runningAmount.subtract(amount).max(BigDecimal.ZERO);
    }
}
