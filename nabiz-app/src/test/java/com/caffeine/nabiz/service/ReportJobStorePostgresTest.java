package com.caffeine.nabiz.service;

import com.caffeine.nabiz.config.ReportingProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ReportJobStore.class, ReportJobStorePostgresTest.ReportingTestConfiguration.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReportJobStorePostgresTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ReportJobStore jobStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanReports() {
        jdbcTemplate.update("DELETE FROM report_item");
        jdbcTemplate.update("DELETE FROM report");
    }

    @Test
    void aggregationUsesPostgresDayPaidOrdersAndFrozenCutoff() {
        Fixture fixture = fixture();
        insertOrder(fixture, "PAID", "CURRENT_DATE + INTERVAL '1 hour'", 2, "50.0000");
        insertOrder(fixture, "PAID", "CURRENT_DATE - INTERVAL '1 minute'", 7, "50.0000");
        insertOrder(fixture, "PAID", "CURRENT_DATE + INTERVAL '13 hours'", 11, "50.0000");
        insertOrder(fixture, "CANCELLED", "CURRENT_DATE + INTERVAL '2 hours'", 13, "50.0000");
        long reportId = insertPendingReport("CURRENT_DATE + INTERVAL '12 hours'");

        ReportClaim claim = jobStore.claimNextPending().orElseThrow();
        assertThat(claim.reportId()).isEqualTo(reportId);

        assertThat(jobStore.loadProductSummaries(claim))
                .singleElement()
                .satisfies(summary -> {
                    assertThat(summary.productId()).isEqualTo(fixture.productId());
                    assertThat(summary.soldQuantity()).isEqualTo(2);
                    assertThat(summary.grossRevenue()).isEqualByComparingTo("100.0000");
                    assertThat(summary.unitCost()).isEqualByComparingTo("20.0000");
                });
    }

    @Test
    void staleOwnerIsFencedAndResumeWritesEachProductOnce() {
        Fixture fixture = fixture();
        long reportId = insertPendingReport("CURRENT_TIMESTAMP");
        ReportClaim staleClaim = jobStore.claimNextPending().orElseThrow();
        assertThat(jobStore.initializeTotal(staleClaim, 1)).isTrue();

        jdbcTemplate.update(
                "UPDATE report SET heartbeat_at = CURRENT_TIMESTAMP - INTERVAL '1 minute' WHERE id = ?",
                reportId);
        assertThat(jobStore.requeueStaleJobs()).isEqualTo(1);

        ProductResult result = ProductResult.success(
                new ReportProductSummary(
                        fixture.productId(), "P-1", "Product", 2,
                        BigDecimal.valueOf(100), BigDecimal.valueOf(20)),
                BigDecimal.valueOf(40), BigDecimal.valueOf(60));
        assertThat(jobStore.saveResult(staleClaim, result)).isFalse();

        ReportClaim resumedClaim = jobStore.claimNextPending().orElseThrow();
        assertThat(resumedClaim.runToken()).isNotEqualTo(staleClaim.runToken());
        assertThat(jobStore.initializeTotal(resumedClaim, 1)).isTrue();
        assertThat(jobStore.saveResult(resumedClaim, result)).isTrue();
        assertThat(jobStore.saveResult(resumedClaim, result)).isFalse();
        assertThat(jobStore.complete(resumedClaim)).isTrue();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT processed_count FROM report WHERE id = ?", Integer.class, reportId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM report WHERE id = ?", String.class, reportId)).isEqualTo("COMPLETED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report_item WHERE report_id = ?", Integer.class, reportId)).isEqualTo(1);
    }

    private Fixture fixture() {
        Long userId = jdbcTemplate.queryForObject("""
                INSERT INTO app_user (username, name, email, password_hash, role, enabled)
                VALUES ('report-user-' || gen_random_uuid(), 'Report User',
                        gen_random_uuid() || '@nabiz.test', '!', 'ROLE_USER', TRUE)
                RETURNING id
                """, Long.class);
        Long productId = jdbcTemplate.queryForObject("""
                INSERT INTO product (code, name, base_price, cost, active)
                VALUES ('P-' || gen_random_uuid(), 'Product', 100.0000, 20.0000, TRUE)
                RETURNING id
                """, Long.class);
        Long campaignId = jdbcTemplate.queryForObject("""
                INSERT INTO campaign (
                    product_id, name, type, discount_value, starts_at, ends_at
                ) VALUES (?, 'Campaign', 'FIXED_PRICE', 50.0000,
                          CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '1 day')
                RETURNING id
                """, Long.class, productId);
        return new Fixture(userId, productId, campaignId);
    }

    private void insertOrder(Fixture fixture, String status, String createdAtExpression,
                             int quantity, String unitPrice) {
        Long orderId = jdbcTemplate.queryForObject("""
                INSERT INTO "order" (user_id, status, created_at)
                VALUES (?, ?, %s)
                RETURNING id
                """.formatted(createdAtExpression), Long.class, fixture.userId(), status);
        jdbcTemplate.update("""
                INSERT INTO order_item (
                    order_id, product_id, campaign_id, quantity, unit_price, base_price,
                    campaign_price, campaign_name, campaign_type, discount_value
                ) VALUES (?, ?, ?, ?, ?::NUMERIC, 100.0000, 50.0000,
                          'Campaign', 'FIXED_PRICE', 50.0000)
                """, orderId, fixture.productId(), fixture.campaignId(), quantity, unitPrice);
    }

    private long insertPendingReport(String cutoffExpression) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO report (
                    report_date, status, created_at, created_by, version,
                    processed_count, total_count, data_cutoff_at, superseded
                ) VALUES (CURRENT_DATE, 'PENDING', CURRENT_TIMESTAMP, 'admin', 1,
                          0, 0, %s, FALSE)
                RETURNING id
                """.formatted(cutoffExpression), Long.class);
    }

    private record Fixture(long userId, long productId, long campaignId) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ReportingTestConfiguration {
        @Bean
        ReportingProperties reportingProperties() {
            return new ReportingProperties(100, Duration.ofSeconds(2), Duration.ofSeconds(1));
        }
    }
}
