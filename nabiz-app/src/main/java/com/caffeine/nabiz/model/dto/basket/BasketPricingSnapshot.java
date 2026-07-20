package com.caffeine.nabiz.model.dto.basket;

import com.caffeine.nabiz.model.entity.BasketItem;
import com.caffeine.nabiz.pricing.PricingContext;

import java.util.List;

public record BasketPricingSnapshot(PricingContext context, List<BasketItem> items) {
}
