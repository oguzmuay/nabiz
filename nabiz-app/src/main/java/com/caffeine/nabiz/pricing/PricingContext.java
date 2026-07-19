package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.model.Segment;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Entity'lerden koparılmış, tek fiyatlandırma çalışmasına ait immutable snapshot.
 */
public record PricingContext(Set<Segment> customerSegments, List<PricingLine> lines) {

    public PricingContext {
        Objects.requireNonNull(customerSegments, "customerSegments");
        Objects.requireNonNull(lines, "lines");
        customerSegments = Set.copyOf(customerSegments);
        lines = List.copyOf(lines);

        Set<Long> lineIds = new HashSet<>();
        if (lines.stream().anyMatch(line -> !lineIds.add(line.id()))) {
            throw new IllegalArgumentException("PricingLine kimlikleri benzersiz olmalıdır");
        }
    }

    public BigDecimal initialTotal() {
        return lines.stream()
                .map(PricingLine::initialTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
