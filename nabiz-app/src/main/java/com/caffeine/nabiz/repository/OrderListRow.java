package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;

public interface OrderListRow {
    Long getOrderId();
    OrderStatus getOrderStatus();
    Instant getOrderCreatedAt();
    BigDecimal getOrderTotalAmount();
    Long getItemId();
    Long getProductId();
    String getProductCode();
    String getProductName();
    Long getCampaignId();
    String getCampaignName();
    int getQuantity();
    BigDecimal getBasePrice();
    BigDecimal getCampaignPrice();
    BigDecimal getUnitPrice();
}
