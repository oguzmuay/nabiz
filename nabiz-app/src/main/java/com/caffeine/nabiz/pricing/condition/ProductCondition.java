package com.caffeine.nabiz.pricing.condition;

import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.pricing.PricingCondition;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingLine;

import java.util.Objects;
import java.util.Set;

public record ProductCondition(Set<Long> acceptedProductIds) implements PricingCondition {

    public ProductCondition {
        Objects.requireNonNull(acceptedProductIds, "acceptedProductIds");
        acceptedProductIds = Set.copyOf(acceptedProductIds);
        if (acceptedProductIds.isEmpty() || acceptedProductIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Ürün koşulu pozitif kimlikler taşımalıdır");
        }
    }

    @Override
    public ConditionDimension dimension() {
        return ConditionDimension.PRODUCT;
    }

    @Override
    public boolean matches(PricingContext context) {
        return context.lines().stream().anyMatch(line -> matches(context, line));
    }

    @Override
    public boolean matches(PricingContext context, PricingLine line) {
        return acceptedProductIds.contains(line.productId());
    }
}
