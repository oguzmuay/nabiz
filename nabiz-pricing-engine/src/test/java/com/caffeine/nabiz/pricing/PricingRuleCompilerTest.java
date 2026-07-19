package com.caffeine.nabiz.pricing;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PricingRuleCompilerTest {

    private final PricingEngine engine = new PricingEngine();

    @Test
    void groupsSameDimensionRowsAsOrAndDifferentDimensionsAsAnd() {
        PricingRuleSpec rule = rule(
                "Premium/kurumsal elektronik/ofis",
                PricingEffectType.FIXED_DISCOUNT,
                "100",
                condition(ConditionDimension.SEGMENT, "PREMIUM"),
                condition(ConditionDimension.SEGMENT, "CORPORATE"),
                condition(ConditionDimension.CATEGORY, "ELECTRONICS"),
                condition(ConditionDimension.CATEGORY, "OFFICE"));

        assertThat(price(List.of(rule), Set.of("CORPORATE"), "OFFICE")).isEqualByComparingTo("400");
        assertThat(price(List.of(rule), Set.of(), "OFFICE")).isEqualByComparingTo("500");
        assertThat(price(List.of(rule), Set.of("PREMIUM"), "COFFEE")).isEqualByComparingTo("500");
    }

    @Test
    void appliesLineRulesBeforeBasketRulesWhilePreservingInputOrderPerPhase() {
        PricingRuleSpec basket = rule(
                "Sepette 100 TL", PricingEffectType.FIXED_DISCOUNT, "100",
                condition(ConditionDimension.SEGMENT, "PREMIUM"));
        PricingRuleSpec firstLine = rule(
                "Önce 200 TL", PricingEffectType.FIXED_DISCOUNT, "200",
                condition(ConditionDimension.CATEGORY, "ELECTRONICS"));
        PricingRuleSpec secondLine = rule(
                "Sonra yüzde 10", PricingEffectType.PERCENTAGE_DISCOUNT, "10",
                condition(ConditionDimension.CATEGORY, "ELECTRONICS"));

        PricingResult result = engine.calculate(
                context(Set.of("PREMIUM"), "ELECTRONICS", "1000"),
                List.of(basket, firstLine, secondLine));

        assertThat(result.finalTotal()).isEqualByComparingTo("620");
        assertThat(result.adjustments())
                .extracting(AppliedAdjustment::ruleName)
                .containsExactly("Önce 200 TL", "Sonra yüzde 10", "Sepette 100 TL");
    }

    private BigDecimal price(List<PricingRuleSpec> rules, Set<String> segments, String category) {
        return engine.calculate(context(segments, category, "500"), rules).finalTotal();
    }

    private PricingContext context(Set<String> segments, String category, String amount) {
        return new PricingContext(
                segments,
                List.of(new PricingLine(1, 10, category, 100, 1, new BigDecimal(amount))));
    }

    private PricingRuleSpec rule(
            String name,
            PricingEffectType effectType,
            String effectValue,
            PricingConditionSpec... conditions) {
        return new PricingRuleSpec(name, List.of(conditions), effectType, new BigDecimal(effectValue));
    }

    private PricingConditionSpec condition(ConditionDimension dimension, String value) {
        return new PricingConditionSpec(dimension, value);
    }
}
