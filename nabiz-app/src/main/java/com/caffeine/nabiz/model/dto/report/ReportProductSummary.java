package com.caffeine.nabiz.model.dto.report;

import java.math.BigDecimal;

public record ReportProductSummary(
        long productId,
        String productCode,
        String productName,
        long soldQuantity,
        BigDecimal grossRevenue,
        BigDecimal unitCost) {
}
