package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.service.OrderService;
import org.springframework.web.bind.annotation.*;

// Iskelet: request/response gövdesi henuz baglanmadi. Yol/metot eslemesi niyeti
// gostersin diye var; imza sonraki adimda DTO ile doldurulacak.
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("")
    public void getCustomersOrders(@RequestParam("customerId") Long customerId) {
        orderService.getCustomersOrders(customerId);
    }
}
