package com.caffeine.nabiz.ui.backend;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("nabiz.backend")
public record BackendProperties(URI baseUrl, Duration connectTimeout, Duration readTimeout) {
}
