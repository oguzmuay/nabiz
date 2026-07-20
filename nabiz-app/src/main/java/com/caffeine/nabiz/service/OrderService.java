package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.dto.order.OrderModels.OrderItemView;
import com.caffeine.nabiz.model.dto.order.OrderModels.OrderView;
import com.caffeine.nabiz.mapper.order.MutableOrder;
import com.caffeine.nabiz.repository.OrderListRow;
import com.caffeine.nabiz.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
            order.addItem(new OrderItemView(
                    row.getItemId(), row.getProductId(), row.getProductCode(), row.getProductName(),
                    row.getCampaignId(), row.getCampaignName(), row.getQuantity(), row.getBasePrice(),
                    row.getCampaignPrice(), row.getUnitPrice()));
        }
        return grouped.values().stream().map(MutableOrder::toView).toList();
    }
}
