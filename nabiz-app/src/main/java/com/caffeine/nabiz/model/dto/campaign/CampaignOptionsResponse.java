package com.caffeine.nabiz.model.dto.campaign;

import com.caffeine.nabiz.model.dto.product.ProductOption;

import java.util.List;

public record CampaignOptionsResponse(
        List<ProductOption> products,
        List<CampaignTypeOption> campaignTypes) {
}
