package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.model.PricingLine;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * Bir veya daha fazla koşulu tek etkiyle birleştiren immutable kural tanımı.
 */
record PricingRuleDefinition(
        String name,
        List<PricingCondition> conditions,
        PricingEffect effect
) {

    public PricingRuleDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Kural adı boş olamaz");
        }
        Objects.requireNonNull(conditions, "conditions");
        Objects.requireNonNull(effect, "effect");
        conditions = List.copyOf(conditions);
        if (conditions.isEmpty()) {
            throw new IllegalArgumentException("Kural en az bir koşul taşımalıdır");
        }

        EnumSet<ConditionDimension> dimensions = EnumSet.noneOf(ConditionDimension.class);
        for (PricingCondition condition : conditions) {
            Objects.requireNonNull(condition, "condition");
            if (!dimensions.add(condition.dimension())) {
                throw new IllegalArgumentException(
                        "Aynı boyut tek koşulda IN/OR değerleriyle ifade edilmelidir: "
                                + condition.dimension());
            }
        }
    }

    public boolean isLineTargeted() {
        return conditions.stream().anyMatch(condition -> condition.dimension().isLineTargeted());
    }

    public boolean matches(PricingContext context) {
        return conditions.stream().allMatch(condition -> condition.matches(context));
    }

    public boolean matches(PricingContext context, PricingLine line) {
        return conditions.stream().allMatch(condition -> condition.matches(context, line));
    }
}
