package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

// Kok istegi kampanya vitrinine yonlendirir; giris yoksa security zaten /login'e alir.
@Controller
public class HomeController {

    @GetMapping("/")
    public String home() {
        return "redirect:/ui/campaigns";
    }

    // Ozel login sayfasi (SecurityConfig loginPage("/login")). Bu esleme olmadan
    // GET /login'in bir handler'i olmaz ve /error uzerinden redirect dongusune girer.
    @GetMapping("/login")
    public String login() {
        return "login";
    }
}
