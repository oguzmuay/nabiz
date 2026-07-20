package com.caffeine.nabiz.model.dto.report;

import com.caffeine.nabiz.model.entity.Report;

public record Submission(Report report, ReportCommandDisposition disposition) {

    public boolean accepted() {
        return disposition != ReportCommandDisposition.COMPLETED;
    }
}
