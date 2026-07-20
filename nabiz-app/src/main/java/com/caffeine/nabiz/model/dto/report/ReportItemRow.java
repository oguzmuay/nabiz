package com.caffeine.nabiz.model.dto.report;

import com.caffeine.nabiz.model.entity.ReportItem;

import java.math.BigDecimal;

public record ReportItemRow(
        Long productId,
        String productCode,
        String productName,
        String status,
        long soldQuantity,
        BigDecimal grossRevenue,
        BigDecimal totalCost,
        BigDecimal margin,
        String errorCode,
        String errorMessage) {

    public static ReportItemRow from(ReportItem item) {
        return new ReportItemRow(
                item.getProductId(), item.getProductCode(), item.getProductName(),
                item.getStatus().name(), item.getSoldQuantity(), item.getGrossRevenue(),
                item.getTotalCost(), item.getMargin(), item.getErrorCode(), item.getErrorMessage());
    }
}
