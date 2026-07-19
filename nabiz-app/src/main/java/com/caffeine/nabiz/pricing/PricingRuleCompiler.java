package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.condition.CampaignCondition;
import com.caffeine.nabiz.pricing.condition.CategoryCondition;
import com.caffeine.nabiz.pricing.condition.ProductCondition;
import com.caffeine.nabiz.pricing.condition.SegmentCondition;
import com.caffeine.nabiz.pricing.effect.FixedDiscountEffect;
import com.caffeine.nabiz.pricing.effect.PercentageDiscountEffect;
import com.caffeine.nabiz.pricing.persistence.RuleCondition;
import com.caffeine.nabiz.pricing.persistence.RuleDefinition;
import com.caffeine.nabiz.pricing.persistence.RuleSetVersion;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Kalıcı admin tanımlarını saf fiyatlandırma çekirdeğinin immutable kurallarına çevirir.
 */
public final class PricingRuleCompiler {

    public List<PricingRuleDefinition> compile(RuleSetVersion ruleSet) {
        Objects.requireNonNull(ruleSet, "ruleSet");

        return ruleSet.getDefinitions().stream()
                .sorted(Comparator.comparing(RuleDefinition::getPhase)
                        .thenComparingInt(RuleDefinition::getSortOrder)
                        .thenComparing(definition -> definition.getId() == null
                                ? Long.MAX_VALUE : definition.getId()))
                .map(this::compile)
                .toList();
    }

    private PricingRuleDefinition compile(RuleDefinition definition) {
        return new PricingRuleDefinition(
                definition.getName(),
                compileConditions(definition.getConditions()),
                switch (definition.getEffectType()) {
                    case PERCENTAGE_DISCOUNT -> new PercentageDiscountEffect(definition.getEffectValue());
                    case FIXED_DISCOUNT -> new FixedDiscountEffect(definition.getEffectValue());
                });
    }

    private List<PricingCondition> compileConditions(List<RuleCondition> persistedConditions) {
        Map<ConditionDimension, Set<Object>> valuesByDimension = new EnumMap<>(ConditionDimension.class);
        for (RuleCondition condition : persistedConditions) {
            valuesByDimension.computeIfAbsent(condition.getDimension(), ignored -> new LinkedHashSet<>())
                    .add(valueOf(condition));
        }

        List<PricingCondition> conditions = new ArrayList<>();
        valuesByDimension.forEach((dimension, values) -> conditions.add(switch (dimension) {
            case SEGMENT -> new SegmentCondition(valuesOf(values, Segment.class));
            case CATEGORY -> new CategoryCondition(valuesOf(values, ProductCategory.class));
            case CAMPAIGN -> new CampaignCondition(valuesOf(values, Long.class));
            case PRODUCT -> new ProductCondition(valuesOf(values, Long.class));
        }));
        return List.copyOf(conditions);
    }

    private Object valueOf(RuleCondition condition) {
        return switch (condition.getDimension()) {
            case SEGMENT -> condition.getSegment();
            case CATEGORY -> condition.getCategory();
            case CAMPAIGN -> condition.getCampaignId();
            case PRODUCT -> condition.getProductId();
        };
    }

    private <T> Set<T> valuesOf(Set<Object> values, Class<T> type) {
        LinkedHashSet<T> typedValues = new LinkedHashSet<>();
        values.forEach(value -> typedValues.add(type.cast(value)));
        return Set.copyOf(typedValues);
    }
}
