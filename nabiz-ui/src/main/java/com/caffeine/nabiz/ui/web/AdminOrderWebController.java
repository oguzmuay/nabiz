package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

// Admin siparis listeleme ekrani (Karar 15). /admin/** security kuraliyla ADMIN'e
// kisitli. Salt-okunur.
@Controller
@RequestMapping("/admin")
public class AdminOrderWebController {

    @GetMapping("/orders")
    public String orders() {
        return "admin/orders";
    }
}
