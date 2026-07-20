package com.caffeine.nabiz.pricing.engine;

import java.math.BigDecimal;

/**
 * O anki ara tutarı yeni ara tutara dönüştüren fiyat etkisi Strategy'si.
 */
interface PricingEffect {

    BigDecimal apply(BigDecimal runningAmount);
}
