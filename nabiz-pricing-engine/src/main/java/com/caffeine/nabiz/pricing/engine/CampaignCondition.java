package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.model.PricingLine;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;
import java.util.Objects;
import java.util.Set;

record CampaignCondition(Set<Long> acceptedCampaignIds) implements PricingCondition {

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
