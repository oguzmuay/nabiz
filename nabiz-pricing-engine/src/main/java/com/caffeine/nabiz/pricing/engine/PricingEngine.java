package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.result.PricingResult;
import com.caffeine.nabiz.pricing.rule.PricingRuleSpec;

import java.util.List;
import java.util.Objects;

/**
 * Public seam of the pricing module. Compilation and calculation are hidden
 * behind one operation over immutable input snapshots.
 */
public final class PricingEngine {

    private final PricingRuleCompiler compiler = new PricingRuleCompiler();
    private final PricingCalculator calculator = new PricingCalculator();

    public PricingResult calculate(PricingContext context, List<PricingRuleSpec> rules) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(rules, "rules");
        return calculator.calculate(context, compiler.compile(rules));
    }
}
