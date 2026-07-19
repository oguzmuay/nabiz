package com.caffeine.nabiz.pricing.effect;

import com.caffeine.nabiz.pricing.PricingEffect;

import java.math.BigDecimal;
import java.util.Objects;

public record PercentageDiscountEffect(BigDecimal percentage) implements PricingEffect {

    public PercentageDiscountEffect {
        Objects.requireNonNull(percentage, "percentage");
        if (percentage.signum() < 0 || percentage.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Yüzde indirim 0 ile 100 arasında olmalıdır");
        }
    }

    @Override
    public BigDecimal apply(BigDecimal runningAmount) {
        Objects.requireNonNull(runningAmount, "runningAmount");
        if (runningAmount.signum() < 0) {
            throw new IllegalArgumentException("Ara tutar negatif olamaz");
        }
        BigDecimal discount = runningAmount.multiply(percentage.movePointLeft(2));
        return runningAmount.subtract(discount).max(BigDecimal.ZERO);
    }
}
