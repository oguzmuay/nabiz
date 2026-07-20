package com.caffeine.nabiz.model.dto.pricing;

import com.caffeine.nabiz.model.dto.common.ApiError;

import java.util.List;

public class PricingValidationError extends ApiError {

    private final List<PricingAdminModels.ValidationIssue> validation;

    public PricingValidationError(
            String message,
            List<String> errors,
            List<PricingAdminModels.ValidationIssue> validation) {
        super(message, errors);
        this.validation = validation;
    }

    public List<PricingAdminModels.ValidationIssue> getValidation() {
        return validation;
    }
}
