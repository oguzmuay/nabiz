package com.caffeine.nabiz.adapter.report;

import com.caffeine.nabiz.model.dto.report.ProductResult;
import com.caffeine.nabiz.model.dto.report.ReportProductSummary;
import com.caffeine.nabiz.port.report.ProductEnricher;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class SimulatedProductEnricher implements ProductEnricher {

    @Override
    public ProductResult enrich(ReportProductSummary summary) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(50, 101));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Ürün zenginleştirmesi kesildi", exception);
        }

        BigDecimal totalCost = summary.unitCost().multiply(BigDecimal.valueOf(summary.soldQuantity()));
        return ProductResult.success(summary, totalCost, summary.grossRevenue().subtract(totalCost));
    }
}
