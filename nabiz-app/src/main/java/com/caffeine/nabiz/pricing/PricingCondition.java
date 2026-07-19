package com.caffeine.nabiz.pricing;

/**
 * Bir kural tanımının eşleşme Strategy'si.
 */
public interface PricingCondition {

    ConditionDimension dimension();

    boolean matches(PricingContext context);

    default boolean matches(PricingContext context, PricingLine line) {
        return matches(context);
    }
}
