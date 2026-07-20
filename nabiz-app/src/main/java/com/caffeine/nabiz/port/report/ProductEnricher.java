package com.caffeine.nabiz.port.report;

import com.caffeine.nabiz.model.dto.report.ProductResult;
import com.caffeine.nabiz.model.dto.report.ReportProductSummary;

public interface ProductEnricher {

    ProductResult enrich(ReportProductSummary summary);
}
