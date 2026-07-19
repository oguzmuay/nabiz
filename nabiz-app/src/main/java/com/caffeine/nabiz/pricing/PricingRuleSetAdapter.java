package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.pricing.persistence.RuleCondition;
import com.caffeine.nabiz.pricing.persistence.RuleDefinition;
import com.caffeine.nabiz.pricing.persistence.RuleSetVersion;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/** Maps Nabiz persistence entities to the pricing module's immutable interface. */
@Component
public class PricingRuleSetAdapter {

    public List<PricingRuleSpec> toSpecs(RuleSetVersion ruleSet) {
        return ruleSet.getDefinitions().stream()
                .sorted(Comparator.comparing(RuleDefinition::getPhase)
                        .thenComparingInt(RuleDefinition::getSortOrder)
                        .thenComparing(definition -> definition.getId() == null
                                ? Long.MAX_VALUE : definition.getId()))
                .map(this::toSpec)
                .toList();
    }

    private PricingRuleSpec toSpec(RuleDefinition definition) {
        return new PricingRuleSpec(
                definition.getName(),
                definition.getConditions().stream().map(this::toSpec).toList(),
                PricingEffectType.valueOf(definition.getEffectType().name()),
                definition.getEffectValue());
    }

    private PricingConditionSpec toSpec(RuleCondition condition) {
        String value = switch (condition.getDimension()) {
            case SEGMENT -> condition.getSegment().name();
            case CATEGORY -> condition.getCategory().name();
            case CAMPAIGN -> condition.getCampaignId().toString();
            case PRODUCT -> condition.getProductId().toString();
        };
        return new PricingConditionSpec(condition.getDimension(), value);
    }
}
