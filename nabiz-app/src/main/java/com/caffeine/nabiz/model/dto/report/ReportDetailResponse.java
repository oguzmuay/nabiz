package com.caffeine.nabiz.model.dto.report;


import java.util.List;

public record ReportDetailResponse(ReportRow report, boolean regenerable, List<ReportItemRow> items) {

    public static ReportDetailResponse from(ReportDetail detail) {
        return new ReportDetailResponse(
                ReportRow.from(detail.report()),
                detail.regenerable(),
                detail.items().stream().map(ReportItemRow::from).toList());
    }
}
