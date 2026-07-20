package com.caffeine.nabiz.pricing.rule;

public enum ConditionDimension {
    SEGMENT(false),
    CATEGORY(true),
    CAMPAIGN(true),
    PRODUCT(true);

    private final boolean lineTargeted;

    ConditionDimension(boolean lineTargeted) {
        this.lineTargeted = lineTargeted;
    }

    public boolean isLineTargeted() {
        return lineTargeted;
    }
}
