package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.service.CampaignService;
import org.springframework.web.bind.annotation.*;

// Iskelet: request/response gövdeleri henuz baglanmadi. Yol/metot eslemeleri
// niyeti gostersin diye var; imzalar sonraki adimda DTO'larla doldurulacak.
@RestController
@RequestMapping("/campaigns")
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @PostMapping
    public void create() {
        campaignService.create();
    }

    @PutMapping("/{id}")
    public void update(@PathVariable Long id) {
        campaignService.update();
    }

    @GetMapping
    public void list() {
        campaignService.list();
    }
}
