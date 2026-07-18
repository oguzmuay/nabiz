package com.caffeine.nabiz.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

// Admin siparis listeleme ekrani (Karar 15). /admin/** security kuraliyla ADMIN'e
// kisitli. Salt-okunur.
@Controller
@RequestMapping("/admin")
public class AdminOrderWebController {

    private final OrderViewService orderViewService;

    public AdminOrderWebController(OrderViewService orderViewService) {
        this.orderViewService = orderViewService;
    }

    @GetMapping("/orders")
    public String orders(Model model) {
        model.addAttribute("orders", orderViewService.listAll());
        return "admin/orders";
    }
}
