package com.caffeine.nabiz.pricing.engine;

import com.caffeine.nabiz.pricing.model.PricingContext;
import com.caffeine.nabiz.pricing.rule.ConditionDimension;
import java.util.Objects;
import java.util.Set;

record SegmentCondition(Set<String> acceptedSegments) implements PricingCondition {

    public SegmentCondition {
        Objects.requireNonNull(acceptedSegments, "acceptedSegments");
        acceptedSegments = Set.copyOf(acceptedSegments);
        if (acceptedSegments.isEmpty()
                || acceptedSegments.stream().anyMatch(segment -> segment == null || segment.isBlank())) {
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
