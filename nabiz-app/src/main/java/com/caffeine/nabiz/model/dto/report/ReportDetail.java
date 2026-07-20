package com.caffeine.nabiz.model.dto.report;

import com.caffeine.nabiz.model.entity.Report;
import com.caffeine.nabiz.model.entity.ReportItem;

import java.util.List;

public record ReportDetail(Report report, List<ReportItem> items, boolean regenerable) {
}
