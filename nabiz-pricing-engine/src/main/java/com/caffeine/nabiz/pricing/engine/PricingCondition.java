package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.model.PricingLine;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;

/**
 * Bir kural tanımının eşleşme Strategy'si.
 */
interface PricingCondition {

    ConditionDimension dimension();

    boolean matches(PricingContext context);

    default boolean matches(PricingContext context, PricingLine line) {
        return matches(context);
    }
}
