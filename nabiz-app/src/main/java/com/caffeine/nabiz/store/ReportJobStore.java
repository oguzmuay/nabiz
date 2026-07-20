package com.caffeine.nabiz.store;

import com.caffeine.nabiz.config.ReportingProperties;
import com.caffeine.nabiz.model.entity.Report;
import com.caffeine.nabiz.model.ReportStatus;
import com.caffeine.nabiz.model.dto.report.ProductResult;
import com.caffeine.nabiz.model.dto.report.ReportClaim;
import com.caffeine.nabiz.model.dto.report.ReportProductSummary;
import com.caffeine.nabiz.repository.OrderRepository;
import com.caffeine.nabiz.repository.ReportItemRepository;
import com.caffeine.nabiz.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class ReportJobStore {

    private final ReportRepository reportRepository;
    private final ReportItemRepository reportItemRepository;
    private final OrderRepository orderRepository;
    private final ReportingProperties properties;

    public ReportJobStore(ReportRepository reportRepository,
                          ReportItemRepository reportItemRepository,
                          OrderRepository orderRepository,
                          ReportingProperties properties) {
        this.reportRepository = reportRepository;
        this.reportItemRepository = reportItemRepository;
        this.orderRepository = orderRepository;
        this.properties = properties;
    }

    @Transactional
    public Optional<ReportClaim> claimNextPending() {
        Optional<Report> pending = reportRepository.findNextPendingForUpdate();
        if (pending.isEmpty()) {
            return Optional.empty();
        }

        Report report = pending.get();
        UUID token = UUID.randomUUID();
        var heartbeatAt = reportRepository.currentDatabaseTimestamp();
        report.setStatus(ReportStatus.RUNNING);
        report.setRunToken(token);
        report.setHeartbeatAt(heartbeatAt);
        report.setFailureReason(null);
        return Optional.of(new ReportClaim(
                report.getId(), report.getReportDate(), report.getDataCutoffAt(), token));
    }

    @Transactional(readOnly = true)
    public List<ReportProductSummary> loadProductSummaries(ReportClaim claim) {
        return orderRepository.findDailyProductSummaries(claim.reportDate(), claim.dataCutoffAt()).stream()
                .map(summary -> new ReportProductSummary(
                        summary.getProductId(),
                        summary.getProductCode(),
                        summary.getProductName(),
                        summary.getSoldQuantity(),
                        summary.getGrossRevenue(),
                        summary.getUnitCost()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Set<Long> findCompletedProductIds(long reportId) {
        return reportItemRepository.findCompletedProductIds(reportId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean initializeTotal(ReportClaim claim, int totalCount) {
        return reportRepository.initializeTotal(
                claim.reportId(), claim.runToken(), totalCount) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean saveResult(ReportClaim claim, ProductResult result) {
        ReportProductSummary summary = result.summary();
        int inserted = reportItemRepository.insertResultIfOwned(
                claim.reportId(),
                summary.productId(),
                summary.productCode(),
                summary.productName(),
                result.status().name(),
                summary.soldQuantity(),
                summary.grossRevenue(),
                result.totalCost(),
                result.margin(),
                result.errorCode(),
                result.errorMessage(),
                claim.runToken());
        return inserted == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean refreshProgress(ReportClaim claim) {
        return reportRepository.refreshProgress(
                claim.reportId(), claim.runToken()) == 1;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean complete(ReportClaim claim) {
        // allOf.join() butun kalem transaction'larinin donmesini bekledi. Bu tek
        // COUNT final degeri kesinlestirir; 500 paralel stale COUNT birbirini ezmez.
        if (reportRepository.refreshProgress(claim.reportId(), claim.runToken()) != 1) {
            return false;
        }
        if (reportRepository.completeIfOwned(claim.reportId(), claim.runToken()) != 1) {
            return false;
        }
        reportRepository.supersedePreviousCompleted(claim.reportDate(), claim.reportId());
        return true;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(ReportClaim claim, Throwable failure) {
        String message = failure.getMessage() == null
                ? failure.getClass().getSimpleName()
                : failure.getClass().getSimpleName() + ": " + failure.getMessage();
        reportRepository.failIfOwned(
                claim.reportId(), claim.runToken(), abbreviate(message, 1000));
    }

    @Transactional
    public int requeueStaleJobs() {
        return reportRepository.requeueStale(properties.staleAfter().toSeconds());
    }

    private static String abbreviate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
