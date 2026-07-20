package com.caffeine.nabiz.store;

import com.caffeine.nabiz.AbstractPostgresTest;
import com.caffeine.nabiz.config.ReportingProperties;
import com.caffeine.nabiz.model.ProductCategory;
import com.caffeine.nabiz.model.ReportStatus;
import com.caffeine.nabiz.model.dto.report.ProductResult;
import com.caffeine.nabiz.model.dto.report.ReportClaim;
import com.caffeine.nabiz.model.dto.report.ReportProductSummary;
import com.caffeine.nabiz.model.entity.Product;
import com.caffeine.nabiz.model.entity.Report;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.repository.ReportItemRepository;
import com.caffeine.nabiz.repository.ReportRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ReportJobStore.class, ReportJobStoreProgressPostgresTest.Config.class})
class ReportJobStoreProgressPostgresTest extends AbstractPostgresTest {

    private static final int PRODUCT_COUNT = 500;

    @Autowired private ReportJobStore jobStore;
    @Autowired private ReportRepository reportRepository;
    @Autowired private ReportItemRepository reportItemRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    void completesFiveHundredConcurrentResultsFromOneFinalDatabaseCount() {
        String codePrefix = "F7-" + UUID.randomUUID() + "-";
        List<Product> products = products(codePrefix);
        productRepository.saveAllAndFlush(products);

        UUID runToken = UUID.randomUUID();
        Report report = runningReport(runToken);
        reportRepository.saveAndFlush(report);
        ReportClaim claim = new ReportClaim(
                report.getId(), report.getReportDate(), report.getDataCutoffAt(), runToken);
        assertThat(jobStore.initializeTotal(claim, PRODUCT_COUNT)).isTrue();

        AtomicInteger inserted = new AtomicInteger();
        Instant startedAt = Instant.now();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CompletableFuture<?>[] writes = products.stream()
                    .map(product -> CompletableFuture.runAsync(() -> {
                        if (jobStore.saveResult(claim, successfulResult(product))) {
                            inserted.incrementAndGet();
                        }
                    }, executor))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(writes).join();
        }

        assertThat(jobStore.complete(claim)).isTrue();
        Duration elapsed = Duration.between(startedAt, Instant.now());

        Report completed = reportRepository.findById(report.getId()).orElseThrow();
        assertThat(inserted).hasValue(PRODUCT_COUNT);
        assertThat(reportItemRepository.findAllByReportIdOrderByProductNameAsc(report.getId()))
                .hasSize(PRODUCT_COUNT);
        assertThat(completed.getStatus()).isEqualTo(ReportStatus.COMPLETED);
        assertThat(completed.getProcessedCount()).isEqualTo(PRODUCT_COUNT);
        assertThat(completed.getTotalCount()).isEqualTo(PRODUCT_COUNT);
        assertThat(elapsed).isLessThan(Duration.ofSeconds(10));
    }

    private List<Product> products(String codePrefix) {
        List<Product> products = new ArrayList<>(PRODUCT_COUNT);
        for (int index = 1; index <= PRODUCT_COUNT; index++) {
            Product product = new Product();
            product.setCode(codePrefix + index);
            product.setName("F7 product " + index);
            product.setCategory(ProductCategory.OTHER);
            product.setBasePrice(new BigDecimal("100.0000"));
            product.setCost(new BigDecimal("60.0000"));
            product.setActive(true);
            products.add(product);
        }
        return products;
    }

    private Report runningReport(UUID runToken) {
        Report report = new Report();
        report.setReportDate(LocalDate.of(2099, 1, 1));
        report.setStatus(ReportStatus.RUNNING);
        report.setCreatedBy("postgres-test");
        report.setVersion(1);
        report.setProcessedCount(0);
        report.setTotalCount(0);
        report.setHeartbeatAt(Instant.now());
        report.setDataCutoffAt(Instant.now());
        report.setSuperseded(false);
        report.setRunToken(runToken);
        return report;
    }

    private ProductResult successfulResult(Product product) {
        ReportProductSummary summary = new ReportProductSummary(
                product.getId(), product.getCode(), product.getName(), 1,
                new BigDecimal("100.0000"), product.getCost());
        return ProductResult.success(
                summary, product.getCost(), new BigDecimal("40.0000"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        ReportingProperties reportingProperties() {
            return new ReportingProperties(
                    100, Duration.ofSeconds(2), Duration.ofSeconds(30));
        }
    }
}
