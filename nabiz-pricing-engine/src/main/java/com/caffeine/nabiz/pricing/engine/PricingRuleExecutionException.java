package com.caffeine.nabiz.pricing.engine;

/**
 * Bir runtime kuralı değerlendirilemediğinde fiyatlandırmayı bütünüyle durdurur.
 */
public class PricingRuleExecutionException extends RuntimeException {

    private final String ruleName;

    public PricingRuleExecutionException(String ruleName, RuntimeException cause) {
        super("Fiyatlandırma kuralı çalıştırılamadı: " + ruleName, cause);
        this.ruleName = ruleName;
    }

    public String getRuleName() {
        return ruleName;
    }
}
