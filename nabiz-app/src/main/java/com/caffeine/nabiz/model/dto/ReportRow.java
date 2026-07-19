package com.caffeine.nabiz.model.dto;

import com.caffeine.nabiz.model.Report;

import java.time.Instant;
import java.time.LocalDate;

public record ReportRow(Long id, LocalDate reportDate, String status, Instant createdAt, String createdBy) {

    public static ReportRow from(Report report) {
        return new ReportRow(
                report.getId(), report.getReportDate(), report.getStatus(),
                report.getCreatedAt(), report.getCreatedBy());
    }
}
