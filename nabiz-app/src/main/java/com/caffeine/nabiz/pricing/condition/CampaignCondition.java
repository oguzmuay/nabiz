package com.caffeine.nabiz.pricing.condition;

import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.pricing.PricingCondition;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingLine;

import java.util.Objects;
import java.util.Set;

public record CampaignCondition(Set<Long> acceptedCampaignIds) implements PricingCondition {

    public CampaignCondition {
        Objects.requireNonNull(acceptedCampaignIds, "acceptedCampaignIds");
        acceptedCampaignIds = Set.copyOf(acceptedCampaignIds);
        if (acceptedCampaignIds.isEmpty() || acceptedCampaignIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Kampanya koşulu pozitif kimlikler taşımalıdır");
        }
    }

    @Override
    public ConditionDimension dimension() {
        return ConditionDimension.CAMPAIGN;
    }

    @Override
    public boolean matches(PricingContext context) {
        return context.lines().stream().anyMatch(line -> matches(context, line));
    }

    @Override
    public boolean matches(PricingContext context, PricingLine line) {
        return acceptedCampaignIds.contains(line.campaignId());
    }
}
