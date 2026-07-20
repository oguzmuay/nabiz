package com.caffeine.nabiz.service;

import com.caffeine.nabiz.AbstractPostgresTest;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ConditionInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleInput;
import com.caffeine.nabiz.model.entity.Product;
import com.caffeine.nabiz.model.entity.RuleCondition;
import com.caffeine.nabiz.model.entity.RuleDefinition;
import com.caffeine.nabiz.model.entity.RuleSetVersion;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.repository.RuleSetVersionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PricingAdminService.class)
class PricingAdminRuleUpdatePostgresTest extends AbstractPostgresTest {

    @Autowired private PricingAdminService pricingAdminService;
    @Autowired private ProductRepository productRepository;
    @Autowired private RuleSetVersionRepository ruleSetRepository;
    @Autowired private EntityManager entityManager;

    @Test
    void updatesRuleWhileKeepingTheSameProductConditionAndZeroDiscount() {
        Product product = new Product();
        product.setCode("RULE-UPDATE-PRODUCT");
        product.setName("Rule update product");
        product.setCategory(ProductCategory.OTHER);
        product.setBasePrice(new BigDecimal("100"));
        product.setCost(new BigDecimal("60"));
        product.setActive(true);
        productRepository.saveAndFlush(product);

        RuleDefinition definition = new RuleDefinition(
                "Original name",
                RulePhase.LINE,
                0,
                RuleEffectType.PERCENTAGE_DISCOUNT,
                BigDecimal.ZERO);
        definition.addCondition(RuleCondition.product(product.getId()));
        RuleSetVersion draft = RuleSetVersion.draft();
        draft.addDefinition(definition);
        ruleSetRepository.saveAndFlush(draft);

        var result = pricingAdminService.updateRule(draft.getId(), definition.getId(), new RuleInput(
                "API kanıt güncel no-op",
                RuleEffectType.PERCENTAGE_DISCOUNT,
                BigDecimal.ZERO,
                List.of(new ConditionInput(
                        ConditionDimension.PRODUCT, null, null, null, product.getId()))));

        assertThat(result.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.name()).isEqualTo("API kanıt güncel no-op");
            assertThat(rule.effectValue()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(rule.conditions()).singleElement()
                    .satisfies(condition -> assertThat(condition.productId()).isEqualTo(product.getId()));
        });

        entityManager.clear();
        Long conditionCount = entityManager.createQuery("""
                select count(condition)
                from RuleCondition condition
                where condition.ruleDefinition.id = :ruleId
                """, Long.class)
                .setParameter("ruleId", definition.getId())
                .getSingleResult();
        assertThat(conditionCount).isOne();
    }
}
