package com.caffeine.nabiz.cache;

import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import com.caffeine.nabiz.model.CampaignType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CampaignCatalogCacheTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final CampaignCatalogCache cache = new CampaignCatalogCache(redis, new ObjectMapper().findAndRegisterModules());

    @Test
    void writesWithFiveSecondTtlAndReadsTheSameList() throws Exception {
        CampaignDto campaign = new CampaignDto(
                7L, "Ürün", 3, "Kampanya", "Açıklama", CampaignType.FIXED_PRICE,
                new java.math.BigDecimal("80"), new java.math.BigDecimal("100"),
                java.time.Instant.parse("2026-07-19T00:00:00Z"),
                java.time.Instant.parse("2026-07-21T00:00:00Z"));
        when(redis.opsForValue()).thenReturn(values);

        cache.put(List.of(campaign));
        verify(values).set(any(), any(), org.mockito.ArgumentMatchers.eq(CampaignCatalogCache.TTL));

        when(values.get(CampaignCatalogCache.KEY)).thenReturn(new ObjectMapper().findAndRegisterModules()
                .writeValueAsString(List.of(campaign)));
        assertThat(cache.get()).isPresent();
        assertThat(cache.get().orElseThrow()).singleElement()
                .extracting(CampaignDto::getId).isEqualTo(7L);
    }

    @Test
    void redisFailureDegradesToMissAndNeverEscapes() {
        when(redis.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        assertThat(cache.get()).isEmpty();
        cache.put(List.of());
    }
}
