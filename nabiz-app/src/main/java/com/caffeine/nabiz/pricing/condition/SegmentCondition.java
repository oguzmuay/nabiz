package com.caffeine.nabiz.pricing.condition;

import com.caffeine.nabiz.model.Segment;
import com.caffeine.nabiz.pricing.ConditionDimension;
import com.caffeine.nabiz.pricing.PricingCondition;
import com.caffeine.nabiz.pricing.PricingContext;

import java.util.Objects;
import java.util.Set;

public record SegmentCondition(Set<Segment> acceptedSegments) implements PricingCondition {

    public SegmentCondition {
        Objects.requireNonNull(acceptedSegments, "acceptedSegments");
        acceptedSegments = Set.copyOf(acceptedSegments);
        if (acceptedSegments.isEmpty()) {
            throw new IllegalArgumentException("Segment koşulu en az bir değer taşımalıdır");
        }
    }

    @Override
    public ConditionDimension dimension() {
        return ConditionDimension.SEGMENT;
    }

    @Override
    public boolean matches(PricingContext context) {
        return context.customerSegments().stream().anyMatch(acceptedSegments::contains);
    }
}
