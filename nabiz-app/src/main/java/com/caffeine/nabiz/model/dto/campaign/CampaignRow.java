package com.caffeine.nabiz.model.dto.campaign;

import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.ProductCategory;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

// Kampanya vitrini icin duz goruntuleme satiri (JPQL constructor expression ile
// tek sorguda doldurulur - N+1 yok). Entity tasimaz; ekranin ihtiyaci kadar alan.
//
// effectivePrice: kampanyanin ETIKET fiyati (F2 kurallari UYGULANMADAN). Karar 13'e
// gore fiyat mutlak degil turetilir; burada yalnizca gorsel amacli o turetme yapilir,
// gercek siparis toplami F2 zinciriyle hesaplanir (bu ekranda degil).
public record CampaignRow(
        Long campaignId,
        String productName,
        ProductCategory category,
        String campaignName,
        String description,
        CampaignType type,
        BigDecimal discountValue,
        BigDecimal basePrice,
        int remaining,
        Instant startsAt,
        Instant endsAt) {

    @JsonProperty
    public BigDecimal effectivePrice() {
        BigDecimal price = switch (type) {
            case PERCENTAGE_DISCOUNT -> basePrice.multiply(BigDecimal.ONE.subtract(discountValue.movePointLeft(2)));
            case FIXED_DISCOUNT -> basePrice.subtract(discountValue).max(BigDecimal.ZERO);
            case FIXED_PRICE -> discountValue;
        };
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    @JsonProperty
    public boolean soldOut() {
        return remaining <= 0;
    }

    // Vitrinde "aktif mi": zaman penceresi icinde ve stok var.
    @JsonProperty
    public boolean active() {
        Instant now = Instant.now();
        return !soldOut() && !now.isBefore(startsAt) && !now.isAfter(endsAt);
    }

    @JsonProperty
    public String categoryLabel() {
        return category.getTr();
    }
}
