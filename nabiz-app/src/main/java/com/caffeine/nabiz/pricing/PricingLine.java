package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.model.ProductCategory;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Fiyatlandırma sırasında bir aktif sepet kaleminin salt-okunur görünümü.
 */
public record PricingLine(
        long id,
        long productId,
        ProductCategory category,
        long campaignId,
        int quantity,
        BigDecimal unitPrice
) {

    public PricingLine {
        if (id <= 0 || productId <= 0 || campaignId <= 0) {
            throw new IllegalArgumentException("Kalem, ürün ve kampanya kimlikleri pozitif olmalıdır");
        }
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(unitPrice, "unitPrice");
        if (quantity <= 0) {
            throw new IllegalArgumentException("Kalem adedi pozitif olmalıdır");
        }
        if (unitPrice.signum() < 0) {
            throw new IllegalArgumentException("Birim fiyat negatif olamaz");
        }
    }

    public BigDecimal initialTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
