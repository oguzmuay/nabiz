package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

// Yalnizca HTML kabugunu dondurur; veri tarayicidan GET /campaigns ile alinir.
@Controller
@RequestMapping("/ui")
public class CampaignWebController {

    @GetMapping("/campaigns")
    public String campaigns() {
        return "campaigns";
    }
}
