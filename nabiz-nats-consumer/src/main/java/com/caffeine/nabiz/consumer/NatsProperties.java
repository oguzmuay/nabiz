package com.caffeine.nabiz.consumer;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param url        NATS sunucu adresi.
 * @param subject    Siparis olaylarinin yayinlandigi konu; nabiz-app'teki outbox
 *                   relay ile ayni olmak zorunda (Karar 8).
 * @param queueGroup Ayni gruptaki tuketiciler bir olayi yalnizca bir kez alir;
 *                   replica sayisi artinca is bolusulur, yayilmaz.
 */
@ConfigurationProperties(prefix = "nabiz.nats")
public record NatsProperties(
        String url,
        String subject,
        String queueGroup
) {
}
