package com.caffeine.nabiz.pricing;

import java.math.BigDecimal;

/**
 * O anki ara tutarı yeni ara tutara dönüştüren fiyat etkisi Strategy'si.
 */
public interface PricingEffect {

    BigDecimal apply(BigDecimal runningAmount);
}
