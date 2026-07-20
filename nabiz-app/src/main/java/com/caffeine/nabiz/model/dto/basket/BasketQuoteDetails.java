package com.caffeine.nabiz.model.dto.basket;

import com.caffeine.nabiz.pricing.result.AdjustmentScope;

import java.math.BigDecimal;
import java.util.List;

public record BasketQuoteDetails(
        long quoteId,
        long basketId,
        long pricingRevision,
        Long ruleSetVersionId,
        BigDecimal initialTotal,
        BigDecimal lineSubtotal,
        BigDecimal basketAdjustmentTotal,
        BigDecimal finalTotal,
        List<Line> lines,
        List<Adjustment> basketAdjustments) {

    public record Line(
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
            AdjustmentScope scope,
            BigDecimal amount,
            BigDecimal resultingAmount) {
    }
}
