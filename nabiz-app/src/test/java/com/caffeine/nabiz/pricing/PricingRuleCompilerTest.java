package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.persistence.RuleCondition;
import com.caffeine.nabiz.pricing.persistence.RuleDefinition;
import com.caffeine.nabiz.pricing.persistence.RuleEffectType;
import com.caffeine.nabiz.pricing.persistence.RulePhase;
import com.caffeine.nabiz.pricing.persistence.RuleSetVersion;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PricingRuleCompilerTest {

    private final PricingRuleCompiler compiler = new PricingRuleCompiler();
    private final PricingCalculator calculator = new PricingCalculator();

    @Test
    void groupsSameDimensionRowsAsOrAndDifferentDimensionsAsAnd() {
        RuleSetVersion ruleSet = RuleSetVersion.draft();
        RuleDefinition definition = rule(
                "Premium/kurumsal elektronik/ofis",
                RulePhase.LINE,
                0,
                RuleEffectType.FIXED_DISCOUNT,
                "100");
        definition.addCondition(RuleCondition.segment(Segment.PREMIUM));
        definition.addCondition(RuleCondition.segment(Segment.CORPORATE));
        definition.addCondition(RuleCondition.category(ProductCategory.ELECTRONICS));
        definition.addCondition(RuleCondition.category(ProductCategory.OFFICE));
        ruleSet.addDefinition(definition);

        List<PricingRuleDefinition> compiled = compiler.compile(ruleSet);

        assertThat(price(compiled, Set.of(Segment.CORPORATE), ProductCategory.OFFICE))
                .isEqualByComparingTo("400");
        assertThat(price(compiled, Set.of(), ProductCategory.OFFICE))
                .isEqualByComparingTo("500");
        assertThat(price(compiled, Set.of(Segment.PREMIUM), ProductCategory.COFFEE))
                .isEqualByComparingTo("500");
    }

    @Test
    void preservesAdminOrderInsideEachPhaseAndPlacesLineRulesFirst() {
        RuleSetVersion ruleSet = RuleSetVersion.draft();
        RuleDefinition basket = rule(
                "Sepette 100 TL", RulePhase.BASKET, 0, RuleEffectType.FIXED_DISCOUNT, "100");
        basket.addCondition(RuleCondition.segment(Segment.PREMIUM));
        RuleDefinition secondLine = rule(
                "Sonra yüzde 10", RulePhase.LINE, 1, RuleEffectType.PERCENTAGE_DISCOUNT, "10");
        secondLine.addCondition(RuleCondition.category(ProductCategory.ELECTRONICS));
        RuleDefinition firstLine = rule(
                "Önce 200 TL", RulePhase.LINE, 0, RuleEffectType.FIXED_DISCOUNT, "200");
        firstLine.addCondition(RuleCondition.category(ProductCategory.ELECTRONICS));
        ruleSet.addDefinition(basket);
        ruleSet.addDefinition(secondLine);
        ruleSet.addDefinition(firstLine);

        PricingResult result = calculator.calculate(
                context(Set.of(Segment.PREMIUM), ProductCategory.ELECTRONICS, "1000"),
                compiler.compile(ruleSet));

        assertThat(result.finalTotal()).isEqualByComparingTo("620");
        assertThat(result.adjustments())
                .extracting(AppliedAdjustment::ruleName)
                .containsExactly("Önce 200 TL", "Sonra yüzde 10", "Sepette 100 TL");
    }

    private BigDecimal price(
            List<PricingRuleDefinition> definitions,
            Set<Segment> segments,
            ProductCategory category) {
        return calculator.calculate(context(segments, category, "500"), definitions).finalTotal();
    }

    private PricingContext context(Set<Segment> segments, ProductCategory category, String amount) {
        return new PricingContext(
                segments,
                List.of(new PricingLine(1, 10, category, 100, 1, new BigDecimal(amount))));
    }

    private RuleDefinition rule(
            String name,
            RulePhase phase,
            int order,
            RuleEffectType effectType,
            String effectValue) {
        return new RuleDefinition(name, phase, order, effectType, new BigDecimal(effectValue));
    }
}
