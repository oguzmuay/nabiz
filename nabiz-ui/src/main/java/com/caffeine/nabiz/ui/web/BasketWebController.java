package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

// Yalnizca HTML kabugunu dondurur; current user REST katmaninda principal'dan gelir.
@Controller
@RequestMapping("/ui")
public class BasketWebController {

    @GetMapping("/basket")
    public String basket() {
        return "basket";
    }
}
