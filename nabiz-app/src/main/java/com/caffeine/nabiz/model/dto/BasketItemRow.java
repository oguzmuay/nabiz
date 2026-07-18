package com.caffeine.nabiz.model.dto;

import com.caffeine.nabiz.model.CampaignType;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

// Sepetteki ACTIVE kalemin goruntuleme satiri. BasketItem fiyat snapshot'i tasimaz
// (Karar 14): fiyat sepette CANLI okunur, bu yuzden birim fiyat burada kampanyadan
// yeniden turetilir (CampaignRow ile ayni etiket-fiyat mantigi).
public record BasketItemRow(
        Long basketItemId,
        String productName,
        String campaignName,
        CampaignType type,
        BigDecimal discountValue,
        BigDecimal basePrice,
        int quantity,
        Instant createdAt) {

    @JsonProperty
    public BigDecimal unitPrice() {
        BigDecimal price = switch (type) {
            case PERCENTAGE_DISCOUNT -> basePrice.multiply(BigDecimal.ONE.subtract(discountValue.movePointLeft(2)));
            case FIXED_DISCOUNT -> basePrice.subtract(discountValue).max(BigDecimal.ZERO);
            case FIXED_PRICE -> discountValue;
        };
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    @JsonProperty
    public BigDecimal lineTotal() {
        return unitPrice().multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }
}
