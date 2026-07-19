package com.caffeine.nabiz.ui.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin/campaigns")
public class AdminCampaignWebController {

    @GetMapping("/new")
    public String newCampaign() {
        return "admin/create-campaign";
    }

    @GetMapping("/{id}/edit")
    public String editCampaign(@PathVariable Long id, Model model) {
        model.addAttribute("campaignId", id);
        return "admin/update-campaign";
    }
}
