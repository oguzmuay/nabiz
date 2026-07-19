package com.caffeine.nabiz.ui.backend;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * UI-owned REST contracts. Enum-like backend values intentionally remain stable
 * strings so this module never imports backend domain or persistence types.
 */
public final class BackendDtos {

    private BackendDtos() {
    }

    public record CampaignList(List<Campaign> campaigns) {
    }

    public record Campaign(
            Long id,
            String productName,
            int remainingStock,
            String name,
            String description,
            String type,
            BigDecimal discountValue,
            BigDecimal basePrice,
            Instant startsAt,
            Instant endsAt,
            BigDecimal effectivePrice,
            boolean soldOut,
            boolean active) {
    }

    public record CampaignMutation(
            Long productId,
            String name,
            String description,
            String type,
            BigDecimal discountValue,
            Instant startsAt,
            Instant endsAt,
            Integer initialStock) {
    }

    public record BasketItem(
            Long basketItemId,
            String productName,
            String campaignName,
            String type,
            BigDecimal discountValue,
            BigDecimal basePrice,
            int quantity,
            Instant createdAt,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {
    }

    public record BasketQuote(
            long quoteId,
            long basketId,
            long pricingRevision,
            Long ruleSetVersionId,
            BigDecimal initialTotal,
            BigDecimal lineSubtotal,
            BigDecimal basketAdjustmentTotal,
            BigDecimal finalTotal,
            List<BasketLine> lines,
            List<Adjustment> basketAdjustments) {
    }

    public record BasketLine(
            long basketItemId,
            String productName,
            String campaignName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal initialTotal,
            BigDecimal finalTotal,
            List<Adjustment> adjustments) {
    }

    public record Adjustment(
            String ruleName,
            String scope,
            BigDecimal amount,
            BigDecimal resultingAmount) {
    }

    public record CampaignOptions(
            List<ProductOption> products,
            List<TypeOption> campaignTypes) {
    }

    public record ProductOption(Long id, String code, String name, BigDecimal basePrice) {
    }

    public record TypeOption(String value, String label) {
    }

    public record Order(
            Long orderId,
            String userName,
            String status,
            Instant createdAt,
            List<OrderItem> items,
            BigDecimal total) {
    }

    public record OrderItem(
            String productName,
            String campaignName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal) {
    }

    public record Report(Long id, LocalDate reportDate, String status, Instant createdAt, String createdBy) {
    }

    public record PricingCatalog(
            List<TypeOption> conditionTypes,
            List<TypeOption> effectTypes,
            List<TypeOption> segments,
            List<TypeOption> categories,
            List<ReferenceOption> campaigns,
            List<ReferenceOption> products) {
    }

    public record ReferenceOption(long value, String label) {
    }

    public record PricingWorkspace(PricingRuleSetSummary active, PricingRuleSet draft) {
    }

    public record PricingRuleSetSummary(
            long id,
            String status,
            Instant createdAt,
            Instant publishedAt,
            int ruleCount) {
    }

    public record PricingRuleSet(
            long id,
            String status,
            Instant createdAt,
            Instant publishedAt,
            List<PricingRule> rules,
            PricingValidation validation) {
    }

    public record PricingRule(
            long id,
            String name,
            String phase,
            int sortOrder,
            String effectType,
            BigDecimal effectValue,
            List<PricingCondition> conditions) {
    }

    public record PricingCondition(
            String dimension,
            String segment,
            String category,
            Long campaignId,
            Long productId) {
    }

    public record PricingValidation(boolean valid, List<PricingValidationIssue> issues) {
    }

    public record PricingValidationIssue(String code, String path, String message) {
    }

    public record PricingRuleInput(
            String name,
            String effectType,
            BigDecimal effectValue,
            List<PricingCondition> conditions) {
    }

    public record PricingReorder(List<Long> ruleIds) {
    }
}
