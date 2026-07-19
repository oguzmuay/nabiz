package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PricingAdminWebController {

    @GetMapping("/admin/pricing-rules")
    public String pricingRules() {
        return "admin/pricing-rules";
    }
}
