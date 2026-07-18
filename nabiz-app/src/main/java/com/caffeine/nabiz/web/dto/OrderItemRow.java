package com.caffeine.nabiz.web.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

// Admin siparis ekraninda tek kalem. Fiyatlar OrderItem'daki SNAPSHOT'tan gelir
// (Karar 4): siparis ne odendiyse onu yansitir, canli fiyattan degil.
public record OrderItemRow(
        String productName,
        String campaignName,
        int quantity,
        BigDecimal unitPrice) {

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }
}
