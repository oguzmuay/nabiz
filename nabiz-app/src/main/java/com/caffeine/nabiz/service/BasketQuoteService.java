package com.caffeine.nabiz.service;

import com.caffeine.nabiz.cache.BasketQuoteCache;
import com.caffeine.nabiz.model.entity.BasketQuote;
import com.caffeine.nabiz.model.entity.BasketQuoteAdjustment;
import com.caffeine.nabiz.model.entity.BasketQuoteLine;
import com.caffeine.nabiz.model.dto.basket.BasketQuoteDetails;
import com.caffeine.nabiz.model.dto.basket.BasketQuoteSnapshot;
import com.caffeine.nabiz.pricing.AdjustmentScope;
import com.caffeine.nabiz.repository.BasketQuoteRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class BasketQuoteService {

    private final BasketQuoteRepository quoteRepository;
    private final BasketQuoteCache quoteCache;

    public BasketQuoteService(BasketQuoteRepository quoteRepository, BasketQuoteCache quoteCache) {
        this.quoteRepository = quoteRepository;
        this.quoteCache = quoteCache;
    }

    @Transactional(readOnly = true)
    public Optional<BasketQuoteSnapshot> findCurrent(long basketId) {
        return quoteRepository.findCurrentKeyByBasketId(basketId).map(key ->
                quoteCache.get(key.getBasketId(), key.getPricingRevision(), key.getRuleSetVersionId())
                        .orElseGet(() -> loadAndCache(key.getQuoteId())));
    }

    @Transactional(readOnly = true)
    public Optional<BasketQuoteDetails> findCurrentDetailsForUser(long userId) {
        return quoteRepository.findCurrentByUserId(userId).map(this::details);
    }

    private BasketQuoteDetails details(BasketQuote quote) {
        Map<Long, List<BasketQuoteAdjustment>> lineAdjustments = quote.getAdjustments().stream()
                .filter(adjustment -> adjustment.getScope() == AdjustmentScope.LINE)
                .collect(Collectors.groupingBy(adjustment -> adjustment.getBasketItem().getId()));
        List<BasketQuoteDetails.Line> lines = quote.getLines().stream()
                .map(line -> line(line, lineAdjustments.getOrDefault(line.getBasketItem().getId(), List.of())))
                .toList();
        List<BasketQuoteDetails.Adjustment> basketAdjustments = quote.getAdjustments().stream()
                .filter(adjustment -> adjustment.getScope() == AdjustmentScope.BASKET)
                .map(this::adjustment)
                .toList();
        BigDecimal lineSubtotal = quote.getLines().stream()
                .map(BasketQuoteLine::getFinalTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal basketAdjustmentTotal = basketAdjustments.stream()
                .map(BasketQuoteDetails.Adjustment::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new BasketQuoteDetails(
                quote.getId(),
                quote.getBasket().getId(),
                quote.getPricingRevision(),
                quote.getRuleSetVersionId(),
                quote.getInitialTotal(),
                lineSubtotal,
                basketAdjustmentTotal,
                quote.getFinalTotal(),
                lines,
                basketAdjustments);
    }

    private BasketQuoteDetails.Line line(
            BasketQuoteLine line,
            List<BasketQuoteAdjustment> adjustments) {
        var item = line.getBasketItem();
        return new BasketQuoteDetails.Line(
                item.getId(),
                item.getProduct().getName(),
                item.getCampaign().getName(),
                item.getQuantity(),
                line.getInitialTotal().divide(BigDecimal.valueOf(item.getQuantity()), 2, RoundingMode.HALF_UP),
                line.getInitialTotal(),
                line.getFinalTotal(),
                adjustments.stream().map(this::adjustment).toList());
    }

    private BasketQuoteDetails.Adjustment adjustment(BasketQuoteAdjustment adjustment) {
        return new BasketQuoteDetails.Adjustment(
                adjustment.getRuleName(),
                adjustment.getScope(),
                adjustment.getAmount(),
                adjustment.getResultingAmount());
    }

    private BasketQuoteSnapshot loadAndCache(long quoteId) {
        BasketQuote quote = quoteRepository.findById(quoteId)
                .orElseThrow(() -> new EntityNotFoundException("Sepet fiyat teklifi bulunamadı: " + quoteId));
        BasketQuoteSnapshot snapshot = new BasketQuoteSnapshot(
                quote.getId(),
                quote.getBasket().getId(),
                quote.getPricingRevision(),
                quote.getRuleSetVersionId(),
                quote.getInitialTotal(),
                quote.getFinalTotal());
        quoteCache.put(snapshot);
        return snapshot;
    }
}
