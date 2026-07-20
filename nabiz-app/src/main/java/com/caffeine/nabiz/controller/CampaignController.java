package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.campaign.CampaignDto;
import com.caffeine.nabiz.model.dto.campaign.CreateCampaignRequest;
import com.caffeine.nabiz.model.dto.campaign.UpdateCampaignRequest;
import com.caffeine.nabiz.model.dto.campaign.CampaignListResponse;
import com.caffeine.nabiz.service.CampaignService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/campaigns")
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CampaignDto create(@Valid @RequestBody CreateCampaignRequest createCampaignRequest) {
        return campaignService.create(createCampaignRequest);
    }

    @PutMapping("/{id}")
    public CampaignDto update(@PathVariable("id") Long id,
                              @Valid @RequestBody UpdateCampaignRequest updateCampaignRequest) {
        return campaignService.update(id, updateCampaignRequest);
    }

    @GetMapping("/{id}")
    public CampaignDto get(@PathVariable("id") Long id) {
        return campaignService.get(id);
    }

    @GetMapping("/active")
    public CampaignListResponse active() {
        return new CampaignListResponse(campaignService.active());
    }
}
