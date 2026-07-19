package com.caffeine.nabiz.model.dto;

import com.caffeine.nabiz.model.dto.PricingAdminModels;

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
