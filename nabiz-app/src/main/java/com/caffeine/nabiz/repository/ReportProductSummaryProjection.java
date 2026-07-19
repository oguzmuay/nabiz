package com.caffeine.nabiz.repository;

import java.math.BigDecimal;

public interface ReportProductSummaryProjection {

    Long getProductId();

    String getProductCode();

    String getProductName();

    Long getSoldQuantity();

    BigDecimal getGrossRevenue();

    BigDecimal getUnitCost();
}
