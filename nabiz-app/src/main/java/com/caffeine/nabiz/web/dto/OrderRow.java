package com.caffeine.nabiz.web.dto;

import com.caffeine.nabiz.model.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

// Admin siparis ekraninda tek siparis + kalemleri. Toplam saklanmaz, kalem
// snapshot'larindan turetilir (Order entity'sindeki notla ayni ilke).
public record OrderRow(
        Long orderId,
        String customerName,
        OrderStatus status,
        Instant createdAt,
        List<OrderItemRow> items) {

    public BigDecimal total() {
        return items.stream()
                .map(OrderItemRow::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
