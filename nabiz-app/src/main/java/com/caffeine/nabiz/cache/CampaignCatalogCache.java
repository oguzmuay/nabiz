package com.caffeine.nabiz.cache;

import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Component
@Slf4j
@RequiredArgsConstructor
/*
    Karar: Anotasyon bazli redis cacheleme islemide yapilabilirdi ancak kodu yazma asamasinda metodlara cache
    eklerken cacheleme isleminde proxy devreye girmesi gerektigi icin metodlarda minimum degisiklikle bu sekilde
    hallettim cunku sistemin suanki durumunda sadece campaignDto cache edip okuyoruz.
 */
public class CampaignCatalogCache {

    static final String KEY = "campaigns:active";
    static final Duration TTL = Duration.ofSeconds(5);
    private static final TypeReference<List<CampaignDto>> CAMPAIGN_LIST = new TypeReference<>() { };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;


    public Optional<List<CampaignDto>> get() {
        try {
            String json = redisTemplate.opsForValue().get(KEY);
            return json == null
                    ? Optional.empty()
                    : Optional.of(List.copyOf(objectMapper.readValue(json, CAMPAIGN_LIST)));
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("Kampanya vitrini cache'i okunamadi; DB kullanilacak", exception);
            return Optional.empty();
        }
    }

    public void put(List<CampaignDto> campaigns) {
        try {
            redisTemplate.opsForValue().set(KEY, objectMapper.writeValueAsString(campaigns), TTL);
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("Kampanya vitrini cache'e yazilamadi; DB sonucu korunuyor", exception);
        }
    }

}
