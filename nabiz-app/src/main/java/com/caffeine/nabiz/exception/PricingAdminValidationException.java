package com.caffeine.nabiz.exception;

import com.caffeine.nabiz.model.dto.pricing.PricingAdminModels;

import java.util.List;

public class PricingAdminValidationException extends RuntimeException {

    private final List<PricingAdminModels.ValidationIssue> issues;

    public PricingAdminValidationException(List<PricingAdminModels.ValidationIssue> issues) {
        this("Kural seti yayınlanmaya hazır değil", issues);
    }

    public PricingAdminValidationException(
            String message,
            List<PricingAdminModels.ValidationIssue> issues) {
        super(message);
        this.issues = List.copyOf(issues);
    }

    public List<PricingAdminModels.ValidationIssue> getIssues() {
        return issues;
    }
}
