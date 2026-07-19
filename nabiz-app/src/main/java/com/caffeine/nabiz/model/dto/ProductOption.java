package com.caffeine.nabiz.model.dto;

import java.math.BigDecimal;

public record ProductOption(Long id, String code, String name, BigDecimal basePrice) {
}
