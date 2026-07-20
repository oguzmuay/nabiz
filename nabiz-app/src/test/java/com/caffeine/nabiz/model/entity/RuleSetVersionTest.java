package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.model.Segment;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleSetVersionTest {

    @Test
    void publishedRuleSetCannotBeChangedThroughDomainMethods() {
        RuleSetVersion ruleSet = RuleSetVersion.draft();
        RuleDefinition definition = new RuleDefinition(
                "Premium elektronik",
                RulePhase.LINE,
                0,
                RuleEffectType.PERCENTAGE_DISCOUNT,
                new BigDecimal("10"));
        definition.addCondition(RuleCondition.segment(Segment.PREMIUM));
        definition.addCondition(RuleCondition.category(ProductCategory.ELECTRONICS));
        ruleSet.addDefinition(definition);

        ruleSet.activate();

        assertThatThrownBy(() -> definition.changeName("Yeni ad"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Yalnız DRAFT kural seti değiştirilebilir");
        assertThatThrownBy(() -> definition.addCondition(RuleCondition.product(42)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ruleSet.removeDefinition(definition))
                .isInstanceOf(IllegalStateException.class);

        ruleSet.markHistorical();
        assertThat(ruleSet.getStatus()).isEqualTo(RuleSetStatus.HISTORICAL);
        assertThatThrownBy(ruleSet::activate).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void conditionFactoriesExposeOnlyTheValueForTheirDimension() {
        RuleCondition segment = RuleCondition.segment(Segment.CORPORATE);
        RuleCondition category = RuleCondition.category(ProductCategory.COFFEE);
        RuleCondition campaign = RuleCondition.campaign(12);
        RuleCondition product = RuleCondition.product(34);

        assertThat(segment.getDimension()).isEqualTo(com.caffeine.nabiz.pricing.ConditionDimension.SEGMENT);
        assertThat(segment.getSegment()).isEqualTo(Segment.CORPORATE);
        assertThat(category.getCategory()).isEqualTo(ProductCategory.COFFEE);
        assertThat(campaign.getCampaignId()).isEqualTo(12);
        assertThat(product.getProductId()).isEqualTo(34);
    }
}
