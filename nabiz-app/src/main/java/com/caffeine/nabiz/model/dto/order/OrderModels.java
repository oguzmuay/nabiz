package com.caffeine.nabiz.model.dto.order;

import com.caffeine.nabiz.model.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderModels {

    private OrderModels() {
    }

    public record OrderView(
            Long id,
            OrderStatus status,
            Instant createdAt,
            BigDecimal totalAmount,
            List<OrderItemView> items) {

        public OrderView {
            items = List.copyOf(items);
        }
    }

    public record OrderItemView(
            Long id,
            Long productId,
            String productCode,
            String productName,
            Long campaignId,
            String campaignName,
            int quantity,
            BigDecimal basePrice,
            BigDecimal campaignPrice,
            BigDecimal unitPrice) {
    }
}
