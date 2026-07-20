package com.caffeine.nabiz.model.dto.order;

import com.caffeine.nabiz.model.OrderStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

// Admin siparis ekraninda tek siparis + kalemleri. Toplam saklanmaz, kalem
// snapshot'larindan turetilir (Order entity'sindeki notla ayni ilke).
public record OrderRow(
        Long orderId,
        String userName,
        OrderStatus status,
        Instant createdAt,
        List<OrderItemRow> items) {

    @JsonProperty
    public BigDecimal total() {
        return items.stream()
                .map(OrderItemRow::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
