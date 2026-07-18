package com.caffeine.nabiz.model.dto;

import com.caffeine.nabiz.model.CampaignType;
import com.caffeine.nabiz.model.Product;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class CampaignDto {
    private Long id;
    private String productName;
    private int remainingStock;
    private String name;
    private String description;
    private CampaignType type;
    private BigDecimal discountValue;
    private BigDecimal basePrice;
    private Instant startsAt;
    private Instant endsAt;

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
        return remainingStock <= 0;
    }

    @JsonProperty
    public boolean active() {
        Instant now = Instant.now();
        return !soldOut() && !now.isBefore(startsAt) && !now.isAfter(endsAt);
    }
}
