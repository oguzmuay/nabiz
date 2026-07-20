package com.caffeine.nabiz.scheduler.worker;

import com.caffeine.nabiz.config.BasketExpirationProperties;
import com.caffeine.nabiz.repository.BasketItemRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BasketExpirationBatchWorkerTest {

    private final BasketItemRepository repository = mock(BasketItemRepository.class);
    private final BasketExpirationProperties properties = new BasketExpirationProperties(
            Duration.ofMinutes(10), 500, 10, Duration.ofMinutes(1));
    private final BasketExpirationBatchWorker worker = new BasketExpirationBatchWorker(
            repository, properties);

    @Test
    void returnsTheNumberOfExpiredBasketItems() {
        when(repository.expireIdleBasketItems(600, 500)).thenReturn(2);

        assertThat(worker.expireBatch()).isEqualTo(2);
    }

    @Test
    void emptyBatchReturnsZero() {
        when(repository.expireIdleBasketItems(600, 500)).thenReturn(0);

        assertThat(worker.expireBatch()).isZero();
    }
}
