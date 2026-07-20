package com.caffeine.nabiz.model.dto.pricing;

import com.caffeine.nabiz.pricing.result.PricingResult;

import java.util.Objects;

public record PricingCalculation(Long ruleSetVersionId, PricingResult result) {

    public PricingCalculation {
        Objects.requireNonNull(result, "result");
    }
}
