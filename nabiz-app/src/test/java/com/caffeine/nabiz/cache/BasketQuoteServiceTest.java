package com.caffeine.nabiz.cache;

import com.caffeine.nabiz.model.entity.Basket;
import com.caffeine.nabiz.model.entity.BasketQuote;
import com.caffeine.nabiz.model.dto.basket.BasketQuoteSnapshot;
import com.caffeine.nabiz.repository.BasketQuoteRepository;
import com.caffeine.nabiz.service.BasketQuoteService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BasketQuoteServiceTest {

    private final BasketQuoteRepository repository = mock(BasketQuoteRepository.class);
    private final BasketQuoteCache cache = mock(BasketQuoteCache.class);
    private final BasketQuoteService service = new BasketQuoteService(repository, cache);

    @Test
    void redisMissFallsBackToThePersistentQuoteAndRepopulatesCache() {
        Basket basket = new Basket();
        ReflectionTestUtils.setField(basket, "id", 7L);
        BasketQuote quote = new BasketQuote(
                basket, 3, 11L, new BigDecimal("1000"), new BigDecimal("720"));
        ReflectionTestUtils.setField(quote, "id", 19L);
        BasketQuoteRepository.CurrentQuoteKey key = key(19L, 7L, 3L, 11L);
        when(repository.findCurrentKeyByBasketId(7L)).thenReturn(Optional.of(key));
        when(cache.get(7L, 3L, 11L)).thenReturn(Optional.empty());
        when(repository.findById(19L)).thenReturn(Optional.of(quote));

        BasketQuoteSnapshot result = service.findCurrent(7L).orElseThrow();

        assertThat(result.finalTotal()).isEqualByComparingTo("720");
        verify(cache).put(result);
    }

    @Test
    void revisionedCacheHitDoesNotReloadTheQuoteBodyFromDatabase() {
        BasketQuoteSnapshot cached = new BasketQuoteSnapshot(
                19, 7, 3, 11L, new BigDecimal("1000"), new BigDecimal("720"));
        BasketQuoteRepository.CurrentQuoteKey key = key(19L, 7L, 3L, 11L);
        when(repository.findCurrentKeyByBasketId(7L)).thenReturn(Optional.of(key));
        when(cache.get(7L, 3L, 11L)).thenReturn(Optional.of(cached));

        assertThat(service.findCurrent(7L)).contains(cached);

        verify(repository, never()).findById(19L);
    }

    @Test
    void cacheKeyContainsBasketRevisionAndRuleSetVersion() {
        assertThat(BasketQuoteCache.key(7, 3, 11L)).isEqualTo("basket-quote:7:3:11");
        assertThat(BasketQuoteCache.key(7, 4, null)).isEqualTo("basket-quote:7:4:none");
    }

    private BasketQuoteRepository.CurrentQuoteKey key(
            long quoteId,
            long basketId,
            long revision,
            Long ruleSetVersionId) {
        BasketQuoteRepository.CurrentQuoteKey key = mock(BasketQuoteRepository.CurrentQuoteKey.class);
        when(key.getQuoteId()).thenReturn(quoteId);
        when(key.getBasketId()).thenReturn(basketId);
        when(key.getPricingRevision()).thenReturn(revision);
        when(key.getRuleSetVersionId()).thenReturn(ruleSetVersionId);
        return key;
    }
}
