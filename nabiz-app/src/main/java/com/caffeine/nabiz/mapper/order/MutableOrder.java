package com.caffeine.nabiz.mapper.order;

import com.caffeine.nabiz.model.OrderStatus;
import com.caffeine.nabiz.model.dto.order.OrderModels.OrderItemView;
import com.caffeine.nabiz.model.dto.order.OrderModels.OrderView;
import com.caffeine.nabiz.repository.OrderListRow;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class MutableOrder {

    private final Long id;
    private final OrderStatus status;
    private final Instant createdAt;
    private final BigDecimal totalAmount;
    private final List<OrderItemView> items = new ArrayList<>();

    public MutableOrder(OrderListRow row) {
        id = row.getOrderId();
        status = row.getOrderStatus();
        createdAt = row.getOrderCreatedAt();
        totalAmount = row.getOrderTotalAmount();
    }

    public void addItem(OrderItemView item) {
        items.add(item);
    }

    public OrderView toView() {
        return new OrderView(id, status, createdAt, totalAmount, items);
    }
}
