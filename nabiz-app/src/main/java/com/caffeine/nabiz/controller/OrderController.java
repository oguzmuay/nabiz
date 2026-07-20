package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.order.OrderModels.OrderView;
import com.caffeine.nabiz.service.OrderService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("")
    public List<OrderView> getCustomerOrders(@RequestParam("customerId") Long customerId) {
        return orderService.getCustomerOrders(customerId);
    }
}
