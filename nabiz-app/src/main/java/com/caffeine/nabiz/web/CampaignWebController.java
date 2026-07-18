package com.caffeine.nabiz.web;

import com.caffeine.nabiz.repository.CampaignRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

// Kampanya vitrini ekrani (Karar 15). Salt-okunur; graded REST /campaigns yuzeyine
// dokunmaz. Ayri /ui prefix'i ile mapping cakismasi onlenir.
@Controller
@RequestMapping("/ui")
public class CampaignWebController {

    private final CampaignRepository campaignRepository;

    public CampaignWebController(CampaignRepository campaignRepository) {
        this.campaignRepository = campaignRepository;
    }

    @GetMapping("/campaigns")
    public String campaigns(Model model) {
        model.addAttribute("campaigns", campaignRepository.findAllForDisplay());
        return "campaigns";
    }
}
