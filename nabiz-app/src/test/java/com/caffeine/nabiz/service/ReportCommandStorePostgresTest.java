package com.caffeine.nabiz.service;

import com.caffeine.nabiz.exception.ReportConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ReportCommandStore.class)
@Testcontainers(disabledWithoutDocker = true)
class ReportCommandStorePostgresTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ReportCommandStore commandStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanReports() {
        jdbcTemplate.update("DELETE FROM report_item");
        jdbcTemplate.update("DELETE FROM report");
    }

    @Test
    void normalRequestReusesActiveThenCompletedReport() {
        ReportCommandStore.CommandResult created = commandStore.requestToday("admin");
        ReportCommandStore.CommandResult active = commandStore.requestToday("admin-2");

        assertThat(created.disposition()).isEqualTo(ReportCommandStore.CommandDisposition.CREATED);
        assertThat(active.reportId()).isEqualTo(created.reportId());
        assertThat(active.disposition()).isEqualTo(ReportCommandStore.CommandDisposition.ACTIVE);

        jdbcTemplate.update("UPDATE report SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP WHERE id = ?",
                created.reportId());
        ReportCommandStore.CommandResult completed = commandStore.requestToday("admin-3");

        assertThat(completed.reportId()).isEqualTo(created.reportId());
        assertThat(completed.disposition()).isEqualTo(ReportCommandStore.CommandDisposition.COMPLETED);
    }

    @Test
    void regenerateRequiresTodaysCurrentCompletedReportAndCreatesNextVersion() {
        ReportCommandStore.CommandResult first = commandStore.requestToday("admin");
        jdbcTemplate.update("UPDATE report SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP WHERE id = ?",
                first.reportId());

        ReportCommandStore.CommandResult regenerated = commandStore.regenerate(first.reportId(), "admin");

        assertThat(regenerated.disposition()).isEqualTo(ReportCommandStore.CommandDisposition.CREATED);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT version FROM report WHERE id = ?", Integer.class, regenerated.reportId()))
                .isEqualTo(2);
        assertThatThrownBy(() -> commandStore.regenerate(regenerated.reportId(), "admin"))
                .isInstanceOf(ReportConflictException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRequestsCreateOnlyOneActiveJob() throws Exception {
        jdbcTemplate.update("DELETE FROM report_item");
        jdbcTemplate.update("DELETE FROM report");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ReportCommandStore.CommandResult>> futures = List.of(
                    executor.submit(() -> requestAfterBarrier(ready, start, "admin-1")),
                    executor.submit(() -> requestAfterBarrier(ready, start, "admin-2")));
            ready.await();
            start.countDown();

            List<ReportCommandStore.CommandResult> results = futures.stream()
                    .map(this::getUnchecked)
                    .toList();
            assertThat(results).extracting(ReportCommandStore.CommandResult::disposition)
                    .containsExactlyInAnyOrder(
                            ReportCommandStore.CommandDisposition.CREATED,
                            ReportCommandStore.CommandDisposition.ACTIVE);
        }

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM report WHERE status IN ('PENDING', 'RUNNING')", Integer.class))
                .isEqualTo(1);
    }

    private ReportCommandStore.CommandResult requestAfterBarrier(
            CountDownLatch ready, CountDownLatch start, String username) throws InterruptedException {
        ready.countDown();
        start.await();
        return commandStore.requestToday(username);
    }

    private ReportCommandStore.CommandResult getUnchecked(Future<ReportCommandStore.CommandResult> future) {
        try {
            return future.get();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
