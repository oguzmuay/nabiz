package com.caffeine.nabiz.controller;

import com.caffeine.nabiz.model.dto.CampaignDto;
import com.caffeine.nabiz.model.dto.request.CreateCampaignRequest;
import com.caffeine.nabiz.model.dto.request.UpdateCampaignRequest;
import com.caffeine.nabiz.model.dto.response.CampaignListResponse;
import com.caffeine.nabiz.service.CampaignService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

    @GetMapping
    //TODO Cache for 5 seconds
    public CampaignListResponse list() {
        return new CampaignListResponse(campaignService.list());
    }
}
