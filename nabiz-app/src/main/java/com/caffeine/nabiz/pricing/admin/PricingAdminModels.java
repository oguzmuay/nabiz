package com.caffeine.nabiz.pricing.admin;

import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.pricing.persistence.RuleEffectType;
import com.caffeine.nabiz.pricing.persistence.RulePhase;
import com.caffeine.nabiz.pricing.persistence.RuleSetStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class PricingAdminModels {

    private PricingAdminModels() {
    }

    public record CatalogView(
            List<TypeOption<ConditionDimension>> conditionTypes,
            List<TypeOption<RuleEffectType>> effectTypes,
            List<TypeOption<Segment>> segments,
            List<TypeOption<ProductCategory>> categories,
            List<ReferenceOption> campaigns,
            List<ReferenceOption> products) {
    }

    public record TypeOption<T>(T value, String label) {
    }

    public record ReferenceOption(long value, String label) {
    }

    public record WorkspaceView(RuleSetSummary active, RuleSetView draft) {
    }

    public record RuleSetSummary(
            long id,
            RuleSetStatus status,
            Instant createdAt,
            Instant publishedAt,
            int ruleCount) {
    }

    public record RuleSetView(
            long id,
            RuleSetStatus status,
            Instant createdAt,
            Instant publishedAt,
            List<RuleView> rules,
            ValidationView validation) {
    }

    public record RuleView(
            long id,
            String name,
            RulePhase phase,
            int sortOrder,
            RuleEffectType effectType,
            BigDecimal effectValue,
            List<ConditionView> conditions) {
    }

    public record ConditionView(
            ConditionDimension dimension,
            Segment segment,
            ProductCategory category,
            Long campaignId,
            Long productId) {
    }

    public record ValidationView(boolean valid, List<ValidationIssue> issues) {
    }

    public record ValidationIssue(String code, String path, String message) {
    }

    public record RuleInput(
            String name,
            RuleEffectType effectType,
            BigDecimal effectValue,
            List<ConditionInput> conditions) {
    }

    public record ConditionInput(
            ConditionDimension dimension,
            Segment segment,
            ProductCategory category,
            Long campaignId,
            Long productId) {
    }

    public record ReorderInput(List<Long> ruleIds) {
    }
}
