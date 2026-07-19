package com.caffeine.nabiz.service;

public interface ProductEnricher {

    ProductResult enrich(ReportProductSummary summary);
}
