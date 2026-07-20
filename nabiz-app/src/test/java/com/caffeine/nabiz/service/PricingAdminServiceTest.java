package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.PricingAdminConflictException;
import com.caffeine.nabiz.exception.PricingAdminValidationException;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.ConditionInput;
import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels.RuleInput;
import com.caffeine.nabiz.model.entity.RuleCondition;
import com.caffeine.nabiz.model.entity.RuleDefinition;
import com.caffeine.nabiz.model.RuleEffectType;
import com.caffeine.nabiz.model.RulePhase;
import com.caffeine.nabiz.model.entity.RuleSetVersion;
import com.caffeine.nabiz.repository.RuleSetVersionRepository;
import com.caffeine.nabiz.repository.CampaignRepository;
import com.caffeine.nabiz.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PricingAdminServiceTest {

    private final RuleSetVersionRepository ruleSetRepository = mock(RuleSetVersionRepository.class);
    private final ProductRepository productRepository = mock(ProductRepository.class);
    private final CampaignRepository campaignRepository = mock(CampaignRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final PricingAdminService service = new PricingAdminService(
            ruleSetRepository, productRepository, campaignRepository, entityManager);

    private RuleSetVersion draft;

    @BeforeEach
    void setUp() {
        draft = RuleSetVersion.draft();
        ReflectionTestUtils.setField(draft, "id", 11L);
        when(ruleSetRepository.findById(11L)).thenReturn(Optional.of(draft));
        when(ruleSetRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(draft));
    }

    @Test
    void derivesBasketPhaseFromSegmentOnlyRule() {
        doAnswer(invocation -> {
            ReflectionTestUtils.setField(draft.getDefinitions().getFirst(), "id", 21L);
            return null;
        }).when(ruleSetRepository).flush();

        var response = service.addRule(11L, new RuleInput(
                "Premium indirimi",
                RuleEffectType.PERCENTAGE_DISCOUNT,
                new BigDecimal("10"),
                List.of(new ConditionInput(
                        ConditionDimension.SEGMENT, Segment.PREMIUM, null, null, null))));

        assertThat(response.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.phase()).isEqualTo(RulePhase.BASKET);
            assertThat(rule.sortOrder()).isZero();
        });
        verify(ruleSetRepository).flush();
    }

    @Test
    void reportsStructuredInputErrorsBeforePersistence() {
        RuleInput invalid = new RuleInput(
                " ", RuleEffectType.PERCENTAGE_DISCOUNT, new BigDecimal("120"), List.of());

        assertThatThrownBy(() -> service.addRule(11L, invalid))
                .isInstanceOf(PricingAdminValidationException.class)
                .satisfies(exception -> assertThat(((PricingAdminValidationException) exception).getIssues())
                        .extracting(PricingAdminModels.ValidationIssue::code)
                        .containsExactly("NAME_REQUIRED", "EFFECT_VALUE_INVALID", "CONDITION_REQUIRED"));
    }

    @Test
    void emptyDraftCannotBePublished() {
        assertThatThrownBy(() -> service.publish(11L))
                .isInstanceOf(PricingAdminValidationException.class)
                .satisfies(exception -> assertThat(((PricingAdminValidationException) exception).getIssues())
                        .singleElement()
                        .extracting(PricingAdminModels.ValidationIssue::code)
                        .isEqualTo("RULE_SET_EMPTY"));
    }

    @Test
    void effectValueMustFitPersistedNumericContract() {
        RuleInput invalid = new RuleInput(
                "Hassas indirim",
                RuleEffectType.FIXED_DISCOUNT,
                new BigDecimal("1.12345"),
                List.of(new ConditionInput(
                        ConditionDimension.SEGMENT, Segment.PREMIUM, null, null, null)));

        assertThatThrownBy(() -> service.addRule(11L, invalid))
                .isInstanceOf(PricingAdminValidationException.class)
                .satisfies(exception -> assertThat(((PricingAdminValidationException) exception).getIssues())
                        .singleElement()
                        .extracting(PricingAdminModels.ValidationIssue::code)
                        .isEqualTo("EFFECT_VALUE_PRECISION"));
    }

    @Test
    void publishedSetCannotBeMutatedThroughAdminModule() {
        draft.activate();

        assertThatThrownBy(() -> service.cancelDraft(11L))
                .isInstanceOf(PricingAdminConflictException.class)
                .hasMessage("Yalnız DRAFT kural seti değiştirilebilir");
    }

    @Test
    void publishRejectsInvalidReferenceAndNonContiguousOrder() {
        RuleDefinition invalid = new RuleDefinition(
                "Kayıp ürün",
                RulePhase.LINE,
                3,
                RuleEffectType.FIXED_DISCOUNT,
                new BigDecimal("10"));
        invalid.addCondition(RuleCondition.product(999L));
        draft.addDefinition(invalid);

        assertThatThrownBy(() -> service.publish(11L))
                .isInstanceOf(PricingAdminValidationException.class)
                .satisfies(exception -> assertThat(((PricingAdminValidationException) exception).getIssues())
                        .extracting(PricingAdminModels.ValidationIssue::code)
                        .containsExactly("REFERENCE_NOT_FOUND", "ORDER_GAP"));
    }

    @Test
    void publishRevalidatesPersistedEffectParameters() {
        RuleDefinition invalid = new RuleDefinition(
                "Bozuk yüzde",
                RulePhase.BASKET,
                0,
                RuleEffectType.PERCENTAGE_DISCOUNT,
                new BigDecimal("10"));
        invalid.addCondition(RuleCondition.segment(Segment.PREMIUM));
        draft.addDefinition(invalid);
        ReflectionTestUtils.setField(invalid, "effectValue", new BigDecimal("101"));

        assertThatThrownBy(() -> service.publish(11L))
                .isInstanceOf(PricingAdminValidationException.class)
                .satisfies(exception -> assertThat(((PricingAdminValidationException) exception).getIssues())
                        .singleElement()
                        .extracting(PricingAdminModels.ValidationIssue::code)
                        .isEqualTo("EFFECT_VALUE_INVALID"));
    }
}
