package com.caffeine.nabiz.pricing;

import com.caffeine.nabiz.pricing.persistence.RuleSetStatus;
import com.caffeine.nabiz.pricing.persistence.RuleSetVersionRepository;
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
    private final PricingRuleCompiler ruleCompiler;
    private final PricingCalculator calculator;

    public PricingService(
            RuleSetVersionRepository ruleSetRepository,
            PricingRuleCompiler ruleCompiler,
            PricingCalculator calculator) {
        this.ruleSetRepository = ruleSetRepository;
        this.ruleCompiler = ruleCompiler;
        this.calculator = calculator;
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
                        calculator.calculate(context, ruleCompiler.compile(ruleSet))))
                .orElseGet(() -> new PricingCalculation(null, calculator.calculate(context, List.of())));
    }
}
