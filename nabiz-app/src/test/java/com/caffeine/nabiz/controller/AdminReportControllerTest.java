package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.entity.AppUser;
import com.caffeine.nabiz.model.entity.Report;
import com.caffeine.nabiz.model.ReportStatus;
import com.caffeine.nabiz.model.Role;
import com.caffeine.nabiz.model.dto.report.ReportDetailResponse;
import com.caffeine.nabiz.model.dto.report.ReportCommandDisposition;
import com.caffeine.nabiz.model.dto.report.ReportRow;
import com.caffeine.nabiz.repository.ProductRepository;
import com.caffeine.nabiz.security.AppUserPrincipal;
import com.caffeine.nabiz.model.dto.report.ReportDetail;
import com.caffeine.nabiz.store.ReportCommandStore;
import com.caffeine.nabiz.service.ReportService;
import com.caffeine.nabiz.model.dto.report.Submission;
import com.caffeine.nabiz.web.OrderViewService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminReportControllerTest {

    private final ReportService reportService = mock(ReportService.class);
    private final AdminUiRestController controller = new AdminUiRestController(
            mock(ProductRepository.class), mock(OrderViewService.class), reportService);
    private final AppUserPrincipal principal = principal();

    @Test
    void createReturnsAcceptedForActiveJobAndOkForCompletedReport() {
        Report pending = report(10L, ReportStatus.PENDING);
        when(reportService.requestToday("admin")).thenReturn(new Submission(
                pending, ReportCommandDisposition.ACTIVE));

        ResponseEntity<ReportRow> accepted = controller.createReport(principal);

        assertThat(accepted.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(accepted.getHeaders().getLocation()).hasPath("/api/admin/reports/10");

        Report completed = report(11L, ReportStatus.COMPLETED);
        when(reportService.requestToday("admin")).thenReturn(new Submission(
                completed, ReportCommandDisposition.COMPLETED));

        ResponseEntity<ReportRow> ok = controller.createReport(principal);

        assertThat(ok.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ok.getHeaders().getLocation()).isNull();
    }

    @Test
    void activeDetailContainsProgressButNoProductItems() {
        Report running = report(10L, ReportStatus.RUNNING);
        running.setProcessedCount(340);
        running.setTotalCount(500);
        when(reportService.find(10L)).thenReturn(
                new ReportDetail(running, List.of(), false));

        ReportDetailResponse response = controller.report(10L);

        assertThat(response.report().status()).isEqualTo("RUNNING");
        assertThat(response.report().processedCount()).isEqualTo(340);
        assertThat(response.report().totalCount()).isEqualTo(500);
        assertThat(response.items()).isEmpty();
        assertThat(response.regenerable()).isFalse();
    }

    private Report report(long id, ReportStatus status) {
        Report report = new Report();
        report.setId(id);
        report.setReportDate(LocalDate.of(2026, 7, 19));
        report.setVersion(1);
        report.setStatus(status);
        report.setCreatedBy("admin");
        report.setDataCutoffAt(Instant.parse("2026-07-19T08:00:00Z"));
        return report;
    }

    private AppUserPrincipal principal() {
        AppUser user = new AppUser();
        user.setUsername("admin");
        user.setPasswordHash("!");
        user.setRole(Role.ROLE_ADMIN);
        user.setEnabled(true);
        return new AppUserPrincipal(user);
    }
}
