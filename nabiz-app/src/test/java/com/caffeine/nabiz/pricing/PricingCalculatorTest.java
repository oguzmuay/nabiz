package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.condition.CampaignCondition;
import com.caffeine.nabiz.pricing.condition.CategoryCondition;
import com.caffeine.nabiz.pricing.condition.ProductCondition;
import com.caffeine.nabiz.pricing.condition.SegmentCondition;
import com.caffeine.nabiz.pricing.effect.FixedDiscountEffect;
import com.caffeine.nabiz.pricing.effect.PercentageDiscountEffect;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @Test
    void compoundsEffectsUsingThePreviousRunningAmount() {
        PricingContext context = new PricingContext(
                Set.of(Segment.PREMIUM),
                List.of(line(1, 10, ProductCategory.ELECTRONICS, 100, "1000")));

        PricingResult result = calculator.calculate(context, List.of(
                segmentRule("200 TL indirim", new FixedDiscountEffect(decimal("200"))),
                segmentRule("Yüzde 10 indirim", new PercentageDiscountEffect(decimal("10")))));

        assertThat(result.initialTotal()).isEqualByComparingTo("1000");
        assertThat(result.finalTotal()).isEqualByComparingTo("720");
        assertThat(result.lineTotals().get(1L)).isEqualByComparingTo("1000");
        assertThat(result.adjustments())
                .extracting(AppliedAdjustment::amount)
                .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .containsExactly(decimal("-200"), decimal("-80"));
        assertThat(result.adjustments()).allMatch(adjustment -> adjustment.scope() == AdjustmentScope.BASKET);
    }

    @Test
    void alwaysAppliesLinePhaseBeforeBasketPhase() {
        PricingContext context = new PricingContext(
                Set.of(Segment.PREMIUM),
                List.of(line(1, 10, ProductCategory.ELECTRONICS, 100, "1000")));
        PricingRuleDefinition basketRule = segmentRule(
                "Sepette 100 TL indirim", new FixedDiscountEffect(decimal("100")));
        PricingRuleDefinition lineRule = new PricingRuleDefinition(
                "Elektronikte yüzde 10 indirim",
                List.of(new CategoryCondition(Set.of(ProductCategory.ELECTRONICS))),
                new PercentageDiscountEffect(decimal("10")));

        PricingResult result = calculator.calculate(context, List.of(basketRule, lineRule));

        assertThat(result.finalTotal()).isEqualByComparingTo("800");
        assertThat(result.adjustments())
                .extracting(AppliedAdjustment::ruleName)
                .containsExactly("Elektronikte yüzde 10 indirim", "Sepette 100 TL indirim");
    }

    @Test
    void lineTargetDoesNotChangeAnUnrelatedLine() {
        PricingLine electronics = line(1, 10, ProductCategory.ELECTRONICS, 100, "1000");
        PricingLine coffee = line(2, 20, ProductCategory.COFFEE, 200, "100");
        PricingContext context = new PricingContext(Set.of(Segment.PREMIUM), List.of(electronics, coffee));
        PricingRuleDefinition rule = new PricingRuleDefinition(
                "Elektronik yüzde 10",
                List.of(new CategoryCondition(Set.of(ProductCategory.ELECTRONICS))),
                new PercentageDiscountEffect(decimal("10")));

        PricingResult result = calculator.calculate(context, List.of(rule));

        assertThat(result.lineTotals().get(1L)).isEqualByComparingTo("900");
        assertThat(result.lineTotals().get(2L)).isEqualByComparingTo("100");
        assertThat(result.finalTotal()).isEqualByComparingTo("1000");
        assertThat(result.adjustments())
                .extracting(AppliedAdjustment::lineId)
                .containsExactly(1L);
    }

    @Test
    void combinesDifferentDimensionsWithAndAndSameDimensionValuesWithInOr() {
        PricingRuleDefinition rule = new PricingRuleDefinition(
                "Premium veya corporate elektronik/ofis",
                List.of(
                        new SegmentCondition(Set.of(Segment.PREMIUM, Segment.CORPORATE)),
                        new CategoryCondition(Set.of(ProductCategory.ELECTRONICS, ProductCategory.OFFICE))),
                new FixedDiscountEffect(decimal("100")));
        PricingLine electronics = line(1, 10, ProductCategory.ELECTRONICS, 100, "500");

        PricingResult matching = calculator.calculate(
                new PricingContext(Set.of(Segment.CORPORATE), List.of(electronics)),
                List.of(rule));
        PricingResult missingSegment = calculator.calculate(
                new PricingContext(Set.of(), List.of(electronics)),
                List.of(rule));
        PricingResult missingCategory = calculator.calculate(
                new PricingContext(
                        Set.of(Segment.PREMIUM),
                        List.of(line(2, 20, ProductCategory.COFFEE, 200, "500"))),
                List.of(rule));

        assertThat(matching.finalTotal()).isEqualByComparingTo("400");
        assertThat(missingSegment.finalTotal()).isEqualByComparingTo("500");
        assertThat(missingCategory.finalTotal()).isEqualByComparingTo("500");
    }

    @Test
    void productAndCampaignHandlersTargetOnlyTheJointlyMatchingLine() {
        PricingContext context = new PricingContext(Set.of(), List.of(
                line(1, 10, ProductCategory.COFFEE, 100, "300"),
                line(2, 10, ProductCategory.COFFEE, 200, "300"),
                line(3, 20, ProductCategory.COFFEE, 100, "300")));
        PricingRuleDefinition rule = new PricingRuleDefinition(
                "Ürün ve kampanya",
                List.of(
                        new ProductCondition(Set.of(10L)),
                        new CampaignCondition(Set.of(100L))),
                new FixedDiscountEffect(decimal("50")));

        PricingResult result = calculator.calculate(context, List.of(rule));

        assertThat(result.lineTotals())
                .containsEntry(1L, decimal("250"))
                .containsEntry(2L, decimal("300"))
                .containsEntry(3L, decimal("300"));
    }

    @Test
    void finalAmountNeverFallsBelowZero() {
        PricingContext context = new PricingContext(
                Set.of(Segment.PREMIUM),
                List.of(line(1, 10, ProductCategory.ELECTRONICS, 100, "1000")));

        PricingResult result = calculator.calculate(
                context,
                List.of(segmentRule("Aşan indirim", new FixedDiscountEffect(decimal("1200")))));

        assertThat(result.finalTotal()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.adjustments().getFirst().amount()).isEqualByComparingTo("-1000");
    }

    @Test
    void calculatorAcceptsNewStrategiesWithoutBeingChanged() {
        PricingCondition quantityCondition = new PricingCondition() {
            @Override
            public ConditionDimension dimension() {
                return ConditionDimension.PRODUCT;
            }

            @Override
            public boolean matches(PricingContext context) {
                return context.lines().stream().anyMatch(line -> line.quantity() >= 2);
            }

            @Override
            public boolean matches(PricingContext context, PricingLine line) {
                return line.quantity() >= 2;
            }
        };
        PricingEffect halfPriceEffect = runningAmount -> runningAmount.movePointLeft(1).multiply(decimal("5"));
        PricingContext context = new PricingContext(
                Set.of(),
                List.of(new PricingLine(1, 10, ProductCategory.COFFEE, 100, 2, decimal("100"))));

        PricingResult result = calculator.calculate(
                context,
                List.of(new PricingRuleDefinition("İki adet yarı fiyat", List.of(quantityCondition), halfPriceEffect)));

        assertThat(result.finalTotal()).isEqualByComparingTo("100");
    }

    @Test
    void runtimeRuleFailureStopsTheWholeCalculationWithRuleContext() {
        PricingContext context = new PricingContext(
                Set.of(Segment.PREMIUM),
                List.of(line(1, 10, ProductCategory.ELECTRONICS, 100, "1000")));
        PricingRuleDefinition broken = segmentRule("Hatalı premium kuralı", runningAmount -> {
            throw new IllegalStateException("simulated rule failure");
        });
        PricingRuleDefinition later = segmentRule(
                "Çalışmaması gereken kural", new FixedDiscountEffect(decimal("100")));

        assertThatThrownBy(() -> calculator.calculate(context, List.of(broken, later)))
                .isInstanceOf(PricingRuleExecutionException.class)
                .hasMessageContaining("Hatalı premium kuralı")
                .hasRootCauseMessage("simulated rule failure");
    }

    private PricingRuleDefinition segmentRule(String name, PricingEffect effect) {
        return new PricingRuleDefinition(
                name,
                List.of(new SegmentCondition(Set.of(Segment.PREMIUM))),
                effect);
    }

    private PricingLine line(
            long id,
            long productId,
            ProductCategory category,
            long campaignId,
            String unitPrice
    ) {
        return new PricingLine(id, productId, category, campaignId, 1, decimal(unitPrice));
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
