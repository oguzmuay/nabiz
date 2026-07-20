package com.caffeine.nabiz.web;

import com.caffeine.nabiz.repository.OrderRepository;
import com.caffeine.nabiz.model.dto.order.OrderItemRow;
import com.caffeine.nabiz.model.dto.order.OrderRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OrderViewService {

    private final OrderRepository orderRepository;

    public OrderViewService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public List<OrderRow> listAll() {
        return orderRepository.findAllWithItems().stream()
                .map(o -> new OrderRow(
                        o.getId(),
                        o.getUser().getName(),
                        o.getStatus(),
                        o.getCreatedAt(),
                        o.getItems().stream()
                                .map(i -> new OrderItemRow(
                                        i.getProduct().getName(),
                                        i.getCampaign().getName(),
                                        i.getQuantity(),
                                        i.getUnitPrice()))
                                .toList()))
                .toList();
    }
}
