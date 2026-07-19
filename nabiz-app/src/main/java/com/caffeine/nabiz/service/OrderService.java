package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.dto.OrderModels.OrderItemView;
import com.caffeine.nabiz.model.dto.OrderModels.OrderView;
import com.caffeine.nabiz.repository.OrderListRow;
import com.caffeine.nabiz.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Iskelet: siparis akisinin cekirdegi (kampanya penceresi -> fiyatlandirma ->
// kosullu atomic stok dusumu -> Order/OrderItem -> outbox, tek transaction; F1/Karar 6)
@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public List<OrderView> getCustomerOrders(Long customerId) {
        Map<Long, MutableOrder> grouped = new LinkedHashMap<>();
        for (OrderListRow row : orderRepository.findOrderRowsByCustomerId(customerId)) {
            MutableOrder order = grouped.computeIfAbsent(row.getOrderId(), ignored -> new MutableOrder(row));
            order.items.add(new OrderItemView(
                    row.getItemId(), row.getProductId(), row.getProductCode(), row.getProductName(),
                    row.getCampaignId(), row.getCampaignName(), row.getQuantity(), row.getBasePrice(),
                    row.getCampaignPrice(), row.getUnitPrice()));
        }
        return grouped.values().stream().map(MutableOrder::toView).toList();
    }

    private static final class MutableOrder {
        private final Long id;
        private final com.caffeine.nabiz.model.OrderStatus status;
        private final java.time.Instant createdAt;
        private final java.math.BigDecimal totalAmount;
        private final List<OrderItemView> items = new ArrayList<>();

        private MutableOrder(OrderListRow row) {
            id = row.getOrderId();
            status = row.getOrderStatus();
            createdAt = row.getOrderCreatedAt();
            totalAmount = row.getOrderTotalAmount();
        }

        private OrderView toView() {
            return new OrderView(id, status, createdAt, totalAmount, items);
        }
    }
}
