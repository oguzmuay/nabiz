package com.caffeine.nabiz.service;

import com.caffeine.nabiz.model.RuleSetStatus;
import com.caffeine.nabiz.model.dto.PricingCalculation;
import com.caffeine.nabiz.pricing.PricingContext;
import com.caffeine.nabiz.pricing.PricingEngine;
import com.caffeine.nabiz.pricing.PricingResult;
import com.caffeine.nabiz.repository.RuleSetVersionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Runtime fiyatlandırmanın uygulama servisi. Yalnızca yayınlanmış global kural
 * setini okur; kalıcı entity'leri saf hesaplama çekirdeğinin sınırında bırakır.
 */
@Service
public class PricingService {

    private final RuleSetVersionRepository ruleSetRepository;
    private final PricingRuleSetAdapter ruleSetAdapter;
    private final PricingEngine pricingEngine;

    public PricingService(
            RuleSetVersionRepository ruleSetRepository,
            PricingRuleSetAdapter ruleSetAdapter,
            PricingEngine pricingEngine) {
        this.ruleSetRepository = ruleSetRepository;
        this.ruleSetAdapter = ruleSetAdapter;
        this.pricingEngine = pricingEngine;
    }

    @Transactional(readOnly = true)
    public PricingResult calculate(PricingContext context) {
        return calculateVersioned(context).result();
    }

    @Transactional(readOnly = true)
    public PricingCalculation calculateVersioned(PricingContext context) {
        Objects.requireNonNull(context, "context");

        return ruleSetRepository.findByStatus(RuleSetStatus.ACTIVE)
                .map(ruleSet -> new PricingCalculation(
                        ruleSet.getId(),
                        pricingEngine.calculate(context, ruleSetAdapter.toSpecs(ruleSet))))
                .orElseGet(() -> new PricingCalculation(null, pricingEngine.calculate(context, List.of())));
    }
}
