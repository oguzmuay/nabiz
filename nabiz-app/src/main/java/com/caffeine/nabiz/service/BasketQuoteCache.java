package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.dto.BasketQuoteSnapshot;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/** Redis yalnızca revizyonlu quote okuma cache'idir; hatası doğruluğu etkilemez. */
@Component
public class BasketQuoteCache {

    private static final Logger log = LoggerFactory.getLogger(BasketQuoteCache.class);
    private static final Duration TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public BasketQuoteCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<BasketQuoteSnapshot> get(long basketId, long revision, Long ruleSetVersionId) {
        String key = key(basketId, revision, ruleSetVersionId);
        try {
            String json = redisTemplate.opsForValue().get(key);
            return json == null
                    ? Optional.empty()
                    : Optional.of(objectMapper.readValue(json, BasketQuoteSnapshot.class));
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("Basket quote cache okunamadı; DB kaynağı kullanılacak: {}", key, exception);
            return Optional.empty();
        }
    }

    public void put(BasketQuoteSnapshot quote) {
        String key = key(quote.basketId(), quote.pricingRevision(), quote.ruleSetVersionId());
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(quote), TTL);
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("Basket quote cache yazılamadı; kalıcı DB quote korunuyor: {}", key, exception);
        }
    }

    static String key(long basketId, long revision, Long ruleSetVersionId) {
        String version = ruleSetVersionId == null ? "none" : ruleSetVersionId.toString();
        return "basket-quote:%d:%d:%s".formatted(basketId, revision, version);
    }
}
