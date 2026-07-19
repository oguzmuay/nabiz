package com.caffeine.nabiz.pricing.condition;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.pricing.PricingCondition;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingLine;

import java.util.Objects;
import java.util.Set;

public record CategoryCondition(Set<ProductCategory> acceptedCategories) implements PricingCondition {

    public CategoryCondition {
        Objects.requireNonNull(acceptedCategories, "acceptedCategories");
        acceptedCategories = Set.copyOf(acceptedCategories);
        if (acceptedCategories.isEmpty()) {
            throw new IllegalArgumentException("Kategori koşulu en az bir değer taşımalıdır");
        }
    }

    @Override
    public ConditionDimension dimension() {
        return ConditionDimension.CATEGORY;
    }

    @Override
    public boolean matches(PricingContext context) {
        return context.lines().stream().anyMatch(line -> matches(context, line));
    }

    @Override
    public boolean matches(PricingContext context, PricingLine line) {
        return acceptedCategories.contains(line.category());
    }
}
