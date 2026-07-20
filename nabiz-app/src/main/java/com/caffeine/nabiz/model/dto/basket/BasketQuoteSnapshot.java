package com.caffeine.nabiz.model.dto.basket;

import java.math.BigDecimal;
import java.util.Objects;

public record BasketQuoteSnapshot(
        long quoteId,
        long basketId,
        long pricingRevision,
        Long ruleSetVersionId,
        BigDecimal initialTotal,
        BigDecimal finalTotal) {

    public BasketQuoteSnapshot {
        Objects.requireNonNull(initialTotal, "initialTotal");
        Objects.requireNonNull(finalTotal, "finalTotal");
    }
}
