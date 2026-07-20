package com.caffeine.nabiz.pricing.rule;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** The persistence-agnostic rule input contract. Ordering is list ordering. */
public record PricingRuleSpec(
        String name,
        List<PricingConditionSpec> conditions,
        PricingEffectType effectType,
        BigDecimal effectValue
) {

    public PricingRuleSpec {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Kural adı boş olamaz");
        }
        name = name.strip();
        Objects.requireNonNull(conditions, "conditions");
        conditions = List.copyOf(conditions);
        if (conditions.isEmpty()) {
            throw new IllegalArgumentException("Kural en az bir koşul taşımalıdır");
        }
        Objects.requireNonNull(effectType, "effectType");
        Objects.requireNonNull(effectValue, "effectValue");
    }
}
