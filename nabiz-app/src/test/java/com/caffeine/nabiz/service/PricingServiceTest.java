package com.caffeine.nabiz.service;

import com.caffeine.nabiz.adapter.pricing.PricingRuleSetAdapter;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.model.entity.RuleCondition;
import com.caffeine.nabiz.model.entity.RuleDefinition;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.model.entity.RuleSetVersion;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingEngine;
import com.caffeine.nabiz.pricing.PricingLine;
import com.caffeine.nabiz.pricing.PricingResult;
import com.caffeine.nabiz.repository.RuleSetVersionRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PricingServiceTest {

    private final RuleSetVersionRepository repository = mock(RuleSetVersionRepository.class);
    private final PricingService service = new PricingService(
            repository, new PricingRuleSetAdapter(), new PricingEngine());

    @Test
    void calculatesWithThePublishedRuleSet() {
        RuleSetVersion active = RuleSetVersion.draft();
        RuleDefinition definition = new RuleDefinition(
                "Premium yüzde 10",
                RulePhase.BASKET,
                0,
                RuleEffectType.PERCENTAGE_DISCOUNT,
                new BigDecimal("10"));
        definition.addCondition(RuleCondition.segment(Segment.PREMIUM));
        active.addDefinition(definition);
        active.activate();
        when(repository.findByStatus(RuleSetStatus.ACTIVE)).thenReturn(Optional.of(active));

        PricingResult result = service.calculate(context());

        assertThat(result.finalTotal()).isEqualByComparingTo("900");
        verify(repository).findByStatus(RuleSetStatus.ACTIVE);
    }

    @Test
    void usesBasePriceWhenNoRuleSetHasBeenPublishedYet() {
        when(repository.findByStatus(RuleSetStatus.ACTIVE)).thenReturn(Optional.empty());

        PricingResult result = service.calculate(context());

        assertThat(result.finalTotal()).isEqualByComparingTo("1000");
        assertThat(result.adjustments()).isEmpty();
    }

    private PricingContext context() {
        return new PricingContext(
                Set.of(Segment.PREMIUM.name()),
                List.of(new PricingLine(
                        1, 10, ProductCategory.ELECTRONICS.name(), 100, 1, new BigDecimal("1000"))));
    }
}
