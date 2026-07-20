package com.caffeine.nabiz.scheduler.worker;

import com.caffeine.nabiz.config.ReportingProperties;
import com.caffeine.nabiz.model.ReportItemStatus;
import com.caffeine.nabiz.model.dto.report.ProductResult;
import com.caffeine.nabiz.model.dto.report.ReportClaim;
import com.caffeine.nabiz.model.dto.report.ReportProductSummary;
import com.caffeine.nabiz.adapter.report.ProductEnricher;
import com.caffeine.nabiz.store.ReportJobStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportJobWorkerTest {

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    @AfterEach
    void shutDownExecutor() {
        executor.shutdownNow();
    }

    @Test
    void processesFiveHundredIoBoundProductsUnderTenSeconds() {
        ReportJobStore store = preparedStore(500);
        ProductEnricher enricher = summary -> {
            sleep(75);
            BigDecimal totalCost = summary.unitCost()
                    .multiply(BigDecimal.valueOf(summary.soldQuantity()));
            return ProductResult.success(summary, totalCost, summary.grossRevenue().subtract(totalCost));
        };
        ReportJobWorker worker = new ReportJobWorker(
                store, enricher, properties(100, Duration.ofSeconds(2)), executor);

        Instant startedAt = Instant.now();
        worker.run(claim());
        Duration elapsed = Duration.between(startedAt, Instant.now());

        assertThat(elapsed).isLessThan(Duration.ofSeconds(10));
        verify(store).initializeTotal(any(), org.mockito.ArgumentMatchers.eq(500));
        verify(store, org.mockito.Mockito.times(500)).saveResult(any(), any());
        verify(store, org.mockito.Mockito.times(10)).refreshProgress(any());
        verify(store).complete(any());
    }

    @Test
    void mapsExceptionAndTimeoutToItemsWithoutFailingReport() {
        List<ProductResult> persisted = new CopyOnWriteArrayList<>();
        ReportJobStore store = preparedStore(3);
        when(store.saveResult(any(), any())).thenAnswer(invocation -> {
            persisted.add(invocation.getArgument(1));
            return true;
        });
        ProductEnricher enricher = summary -> {
            if (summary.productId() == 1) {
                sleep(200);
            }
            if (summary.productId() == 2) {
                throw new IllegalStateException("enrichment unavailable");
            }
            return ProductResult.success(summary, BigDecimal.ONE, BigDecimal.TEN);
        };
        ReportJobWorker worker = new ReportJobWorker(
                store, enricher, properties(10, Duration.ofMillis(30)), executor);

        worker.run(claim());

        assertThat(persisted).extracting(ProductResult::status)
                .containsExactlyInAnyOrder(
                        ReportItemStatus.TIMEOUT, ReportItemStatus.FAILED, ReportItemStatus.SUCCESS);
        verify(store).complete(any());
        verify(store, org.mockito.Mockito.never()).fail(any(), any());
    }

    private ReportJobStore preparedStore(int productCount) {
        ReportJobStore store = mock(ReportJobStore.class);
        List<ReportProductSummary> summaries = java.util.stream.LongStream.rangeClosed(1, productCount)
                .mapToObj(this::summary)
                .toList();
        when(store.loadProductSummaries(any())).thenReturn(summaries);
        when(store.initializeTotal(any(), anyInt())).thenReturn(true);
        when(store.findCompletedProductIds(any(Long.class))).thenReturn(Set.of());
        when(store.saveResult(any(), any())).thenReturn(true);
        when(store.complete(any())).thenReturn(true);
        return store;
    }

    private ReportProductSummary summary(long productId) {
        return new ReportProductSummary(
                productId,
                "P-" + productId,
                "Product " + productId,
                2,
                BigDecimal.valueOf(100),
                BigDecimal.valueOf(20));
    }

    private ReportClaim claim() {
        return new ReportClaim(10L, LocalDate.of(2026, 7, 19), Instant.now(), UUID.randomUUID());
    }

    private ReportingProperties properties(int concurrency, Duration timeout) {
        return new ReportingProperties(concurrency, timeout, Duration.ofSeconds(30));
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
