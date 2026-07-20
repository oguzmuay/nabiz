package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.model.PricingLine;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;
import java.util.Objects;
import java.util.Set;

record CategoryCondition(Set<String> acceptedCategories) implements PricingCondition {

    public CategoryCondition {
        Objects.requireNonNull(acceptedCategories, "acceptedCategories");
        acceptedCategories = Set.copyOf(acceptedCategories);
        if (acceptedCategories.isEmpty()
                || acceptedCategories.stream().anyMatch(category -> category == null || category.isBlank())) {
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
