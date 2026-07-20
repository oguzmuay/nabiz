package com.caffeine.nabiz.scheduler.worker;

import com.caffeine.nabiz.config.ReportingProperties;
import com.caffeine.nabiz.model.dto.report.ProductResult;
import com.caffeine.nabiz.model.dto.report.ReportClaim;
import com.caffeine.nabiz.model.dto.report.ReportProductSummary;
import com.caffeine.nabiz.adapter.report.ProductEnricher;
import com.caffeine.nabiz.store.ReportJobStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@Service
public class ReportJobWorker {

    private static final Logger log = LoggerFactory.getLogger(ReportJobWorker.class);
    private static final int PROGRESS_BATCH_SIZE = 50;

    private final ReportJobStore jobStore;
    private final ProductEnricher productEnricher;
    private final ReportingProperties properties;
    private final ExecutorService executor;
    private final Semaphore enrichmentBulkhead;

    public ReportJobWorker(ReportJobStore jobStore,
                           ProductEnricher productEnricher,
                           ReportingProperties properties,
                           ExecutorService reportVirtualThreadExecutor) {
        this.jobStore = jobStore;
        this.productEnricher = productEnricher;
        this.properties = properties;
        this.executor = reportVirtualThreadExecutor;
        this.enrichmentBulkhead = new Semaphore(properties.enrichmentConcurrency());
    }

    public void run(ReportClaim claim) {
        try {
            List<ReportProductSummary> summaries = jobStore.loadProductSummaries(claim);
            if (!jobStore.initializeTotal(claim, summaries.size())) {
                return;
            }
            Set<Long> completedProductIds = jobStore.findCompletedProductIds(claim.reportId());
            ProgressTracker progressTracker = new ProgressTracker(claim);
            CompletableFuture<?>[] tasks = summaries.stream()
                    .filter(summary -> !completedProductIds.contains(summary.productId()))
                    .map(summary -> enrichAndPersist(claim, summary, progressTracker))
                    .toArray(CompletableFuture[]::new);

            CompletableFuture.allOf(tasks).join();
            if (jobStore.complete(claim)) {
                log.info("F7 report completed: reportId={}, products={}", claim.reportId(), summaries.size());
            }
        } catch (RuntimeException failure) {
            log.error("F7 report failed: reportId={}", claim.reportId(), failure);
            jobStore.fail(claim, failure);
        }
    }

    private CompletableFuture<Void> enrichAndPersist(ReportClaim claim,
                                                     ReportProductSummary summary,
                                                     ProgressTracker progressTracker) {
        return CompletableFuture.supplyAsync(() -> enrichWithBulkhead(summary), executor)
                .orTimeout(properties.itemTimeout().toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(exception -> ProductResult.failed(summary, exception))
                .thenAcceptAsync(result -> {
                    if (jobStore.saveResult(claim, result)) {
                        progressTracker.itemPersisted();
                    }
                }, executor);
    }

    private ProductResult enrichWithBulkhead(ReportProductSummary summary) {
        boolean acquired = false;
        try {
            enrichmentBulkhead.acquire();
            acquired = true;
            return productEnricher.enrich(summary);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Zenginleştirme sırası kesildi", exception);
        } finally {
            if (acquired) {
                enrichmentBulkhead.release();
            }
        }
    }

    // Kalem transaction'lari ayni report satirini guncellerse PostgreSQL'de hot-row
    // kuyrugu olusur. Tek tracker, her 50 kalemde bir COUNT/heartbeat yazar; final
    // kesin COUNT ise ReportJobStore.complete icinde yapilir.
    private final class ProgressTracker {

        private final ReportClaim claim;
        private int persistedSinceLastFlush;

        private ProgressTracker(ReportClaim claim) {
            this.claim = claim;
        }

        private synchronized void itemPersisted() {
            persistedSinceLastFlush++;
            if (persistedSinceLastFlush == PROGRESS_BATCH_SIZE) {
                jobStore.refreshProgress(claim);
                persistedSinceLastFlush = 0;
            }
        }
    }
}
