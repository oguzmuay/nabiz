package com.caffeine.nabiz.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Yayin (relay) tarafinin NATS ayarlari.
 *
 * @param url     NATS sunucu adresi.
 * @param subject Siparis olaylarinin yayinlandigi konu; nabiz-nats-consumer'in
 *                dinledigi subject ile ayni olmak zorunda (Karar 8).
 */
@ConfigurationProperties(prefix = "nabiz.nats")
public record NatsProperties(String url, String subject) {
}
