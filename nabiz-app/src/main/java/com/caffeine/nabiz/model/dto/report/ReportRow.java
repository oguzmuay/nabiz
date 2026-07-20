package com.caffeine.nabiz.model.dto.report;

import com.caffeine.nabiz.model.entity.Report;

import java.time.Instant;
import java.time.LocalDate;

public record ReportRow(
        Long id,
        LocalDate reportDate,
        int version,
        String status,
        int processedCount,
        int totalCount,
        boolean superseded,
        Instant createdAt,
        Instant completedAt,
        String createdBy,
        String failureReason) {

    public static ReportRow from(Report report) {
        return new ReportRow(
                report.getId(), report.getReportDate(), report.getVersion(), report.getStatus().name(),
                report.getProcessedCount(), report.getTotalCount(), report.isSuperseded(),
                report.getCreatedAt(), report.getCompletedAt(), report.getCreatedBy(),
                report.getFailureReason());
    }
}
