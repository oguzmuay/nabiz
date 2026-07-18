package com.caffeine.nabiz.web;

import com.caffeine.nabiz.repository.OrderRepository;
import com.caffeine.nabiz.web.dto.OrderItemRow;
import com.caffeine.nabiz.web.dto.OrderRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Admin siparis ekranini besleyen salt-okunur okuma servisi (Karar 15). Entity'leri
// fetch join ile yukleyip DTO'ya cevirir; boylece view'e detached, tam-yuklu veri
// gider (open-in-view: false ile uyumlu). Graded OrderService iskeletine dokunmaz.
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
                        o.getCustomer().getName(),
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
