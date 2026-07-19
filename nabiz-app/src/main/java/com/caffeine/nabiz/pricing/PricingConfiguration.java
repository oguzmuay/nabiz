package com.caffeine.nabiz.pricing;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class PricingConfiguration {

    @Bean
    PricingEngine pricingEngine() {
        return new PricingEngine();
    }
}
