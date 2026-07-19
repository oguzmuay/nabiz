package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.response.MessageResponse;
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
    public MessageResponse getUserOrders(@RequestParam("userId") Long userId) {
        orderService.getUserOrders(userId);
        return new MessageResponse("User orders retrieved successfully");
    }
}
