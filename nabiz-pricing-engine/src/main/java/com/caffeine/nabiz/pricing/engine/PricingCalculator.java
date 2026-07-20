package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.model.PricingLine;
import com.caffeine.nabiz.pricing.result.AdjustmentScope;
import com.caffeine.nabiz.pricing.result.AppliedAdjustment;
import com.caffeine.nabiz.pricing.result.PricingResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Saf fiyatlandırma modülünün package-private hesaplama uygulaması. */
final class PricingCalculator {

    PricingResult calculate(PricingContext context, List<PricingRuleDefinition> definitions) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(definitions, "definitions");
        List<PricingRuleDefinition> ruleDefinitions = List.copyOf(definitions);

        Map<Long, BigDecimal> lineTotals = new LinkedHashMap<>();
        context.lines().forEach(line -> lineTotals.put(line.id(), line.initialTotal()));
        List<AppliedAdjustment> adjustments = new ArrayList<>();

        ruleDefinitions.stream()
                .filter(PricingRuleDefinition::isLineTargeted)
                .forEach(definition -> executeRule(definition,
                        () -> applyToMatchingLines(context, definition, lineTotals, adjustments)));

        BigDecimal runningTotal = lineTotals.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        for (PricingRuleDefinition definition : ruleDefinitions) {
            if (definition.isLineTargeted()) {
                continue;
            }
            try {
                if (!definition.matches(context)) {
                    continue;
                }
                BigDecimal result = applyEffect(definition.effect(), runningTotal);
                adjustments.add(new AppliedAdjustment(
                        definition.name(),
                        AdjustmentScope.BASKET,
                        null,
                        result.subtract(runningTotal),
                        result));
                runningTotal = result;
            } catch (RuntimeException exception) {
                throw executionFailure(definition, exception);
            }
        }

        return new PricingResult(context.initialTotal(), lineTotals, adjustments, runningTotal.max(BigDecimal.ZERO));
    }

    private void applyToMatchingLines(
            PricingContext context,
            PricingRuleDefinition definition,
            Map<Long, BigDecimal> lineTotals,
            List<AppliedAdjustment> adjustments
    ) {
        for (PricingLine line : context.lines()) {
            if (!definition.matches(context, line)) {
                continue;
            }
            BigDecimal runningAmount = lineTotals.get(line.id());
            BigDecimal result = applyEffect(definition.effect(), runningAmount);
            lineTotals.put(line.id(), result);
            adjustments.add(new AppliedAdjustment(
                    definition.name(),
                    AdjustmentScope.LINE,
                    line.id(),
                    result.subtract(runningAmount),
                    result));
        }
    }

    private BigDecimal applyEffect(PricingEffect effect, BigDecimal runningAmount) {
        BigDecimal result = Objects.requireNonNull(
                effect.apply(runningAmount),
                "PricingEffect null sonuç döndü");
        if (result.signum() < 0 || result.compareTo(runningAmount) > 0) {
            throw new IllegalStateException("PricingEffect ara tutarı negatif yapamaz veya artıramaz");
        }
        return result;
    }

    private void executeRule(PricingRuleDefinition definition, Runnable execution) {
        try {
            execution.run();
        } catch (RuntimeException exception) {
            throw executionFailure(definition, exception);
        }
    }

    private PricingRuleExecutionException executionFailure(
            PricingRuleDefinition definition,
            RuntimeException exception) {
        if (exception instanceof PricingRuleExecutionException pricingException) {
            return pricingException;
        }
        return new PricingRuleExecutionException(definition.name(), exception);
    }
}
