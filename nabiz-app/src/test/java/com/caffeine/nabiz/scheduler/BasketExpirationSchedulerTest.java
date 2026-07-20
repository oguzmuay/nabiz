package com.caffeine.nabiz.scheduler;

import com.caffeine.nabiz.config.BasketExpirationProperties;
import com.caffeine.nabiz.scheduler.worker.BasketExpirationBatchWorker;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BasketExpirationSchedulerTest {

    private static final int BATCH_SIZE = 500;

    private final BasketExpirationBatchWorker worker = mock(BasketExpirationBatchWorker.class);

    @Test
    void stopsAtConfiguredBatchLimit() {
        when(worker.expireBatch()).thenReturn(BATCH_SIZE);

        scheduler(10).expireIdleBasketItems();

        verify(worker, org.mockito.Mockito.times(10)).expireBatch();
    }

    @Test
    void stopsEarlyAfterPartialBatch() {
        when(worker.expireBatch()).thenReturn(BATCH_SIZE, 37);

        scheduler(10).expireIdleBasketItems();

        verify(worker, org.mockito.Mockito.times(2)).expireBatch();
    }

    @Test
    void stopsRunImmediatelyWhenBatchFails() {
        IllegalStateException failure = new IllegalStateException("database unavailable");
        when(worker.expireBatch()).thenReturn(BATCH_SIZE).thenThrow(failure);

        assertThatThrownBy(() -> scheduler(10).expireIdleBasketItems())
                .isSameAs(failure);
        verify(worker, org.mockito.Mockito.times(2)).expireBatch();
    }

    @Test
    void workerOpensEachBatchWithRequiresNewPropagation() throws NoSuchMethodException {
        Transactional transactional = BasketExpirationBatchWorker.class
                .getMethod("expireBatch")
                .getAnnotation(Transactional.class);
        Transactional schedulerTransaction = BasketExpirationScheduler.class
                .getMethod("expireIdleBasketItems")
                .getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(schedulerTransaction).isNull();
    }

    @Test
    void batchSizeHasNoUpperLimitButMustBePositive() {
        BasketExpirationProperties largeBatch = properties(Integer.MAX_VALUE, 10);

        assertThat(largeBatch.batchSize()).isEqualTo(Integer.MAX_VALUE);
        assertThatThrownBy(() -> properties(0, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("batch size");
    }

    private BasketExpirationScheduler scheduler(int maxBatches) {
        return new BasketExpirationScheduler(worker, properties(BATCH_SIZE, maxBatches));
    }

    private BasketExpirationProperties properties(int batchSize, int maxBatches) {
        return new BasketExpirationProperties(
                Duration.ofMinutes(10), batchSize, maxBatches, Duration.ofMinutes(1));
    }
}
