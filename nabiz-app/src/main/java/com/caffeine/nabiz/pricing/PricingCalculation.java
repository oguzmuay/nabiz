package com.caffeine.nabiz.pricing;

import java.util.Objects;

public record PricingCalculation(Long ruleSetVersionId, PricingResult result) {

    public PricingCalculation {
        Objects.requireNonNull(result, "result");
    }
}
