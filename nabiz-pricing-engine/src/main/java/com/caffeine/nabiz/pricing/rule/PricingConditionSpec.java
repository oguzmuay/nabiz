package com.caffeine.nabiz.pricing.rule;

import java.util.Objects;

/** A transport-neutral persisted-condition snapshot consumed by the engine. */
public record PricingConditionSpec(ConditionDimension dimension, String value) {

    public PricingConditionSpec {
        Objects.requireNonNull(dimension, "dimension");
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Koşul değeri boş olamaz");
        }
        value = value.strip();
    }
}
