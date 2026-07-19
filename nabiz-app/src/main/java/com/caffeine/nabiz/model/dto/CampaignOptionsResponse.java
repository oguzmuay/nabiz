package com.caffeine.nabiz.model.dto;

import java.util.List;

public record CampaignOptionsResponse(
        List<ProductOption> products,
        List<CampaignTypeOption> campaignTypes) {
}
