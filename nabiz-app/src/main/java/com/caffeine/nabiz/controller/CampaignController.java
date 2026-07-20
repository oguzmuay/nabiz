package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.campaign.CampaignListResponse;
import com.caffeine.nabiz.service.CampaignService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/campaigns")
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @GetMapping("/active")
    public CampaignListResponse active() {
        return new CampaignListResponse(campaignService.active());
    }
}
