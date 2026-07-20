package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.rule.ConditionDimension;
import com.caffeine.nabiz.pricing.rule.PricingConditionSpec;
import com.caffeine.nabiz.pricing.rule.PricingRuleSpec;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Compiles transport-neutral rule specifications into executable strategies. */
final class PricingRuleCompiler {

    List<PricingRuleDefinition> compile(List<PricingRuleSpec> rules) {
        Objects.requireNonNull(rules, "rules");
        return List.copyOf(rules).stream().map(this::compile).toList();
    }

    private PricingRuleDefinition compile(PricingRuleSpec rule) {
        return new PricingRuleDefinition(
                rule.name(),
                compileConditions(rule.conditions()),
                switch (rule.effectType()) {
                    case PERCENTAGE_DISCOUNT -> new PercentageDiscountEffect(rule.effectValue());
                    case FIXED_DISCOUNT -> new FixedDiscountEffect(rule.effectValue());
                });
    }

    private List<PricingCondition> compileConditions(List<PricingConditionSpec> conditionSpecs) {
        Map<ConditionDimension, Set<String>> valuesByDimension = new EnumMap<>(ConditionDimension.class);
        for (PricingConditionSpec condition : conditionSpecs) {
            valuesByDimension.computeIfAbsent(condition.dimension(), ignored -> new LinkedHashSet<>())
                    .add(condition.value());
        }

        List<PricingCondition> conditions = new ArrayList<>();
        valuesByDimension.forEach((dimension, values) -> conditions.add(switch (dimension) {
            case SEGMENT -> new SegmentCondition(Set.copyOf(values));
            case CATEGORY -> new CategoryCondition(Set.copyOf(values));
            case CAMPAIGN -> new CampaignCondition(longValues(values, "kampanya"));
            case PRODUCT -> new ProductCondition(longValues(values, "ürün"));
        }));
        return List.copyOf(conditions);
    }

    private Set<Long> longValues(Set<String> values, String label) {
        LinkedHashSet<Long> typedValues = new LinkedHashSet<>();
        values.forEach(value -> {
            try {
                typedValues.add(Long.valueOf(value));
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Geçersiz " + label + " koşul değeri: " + value, exception);
            }
        });
        return Set.copyOf(typedValues);
    }
}
