package com.caffeine.nabiz.repository;

import com.caffeine.nabiz.model.entity.BasketQuote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface BasketQuoteRepository extends JpaRepository<BasketQuote, Long> {

    interface CurrentQuoteKey {
        Long getQuoteId();

        Long getBasketId();

        Long getPricingRevision();

        Long getRuleSetVersionId();
    }

    @Query("""
            SELECT quote
            FROM BasketQuote quote
            WHERE quote.basket.id = :basketId
              AND quote.pricingRevision = quote.basket.pricingRevision
            """)
    Optional<BasketQuote> findCurrentByBasketId(@Param("basketId") long basketId);

    @Query("""
            SELECT quote
            FROM BasketQuote quote
            WHERE quote.basket.user.id = :userId
              AND quote.pricingRevision = quote.basket.pricingRevision
            """)
    Optional<BasketQuote> findCurrentByUserId(@Param("userId") long userId);

    @Query("""
            SELECT quote.id AS quoteId,
                   quote.basket.id AS basketId,
                   quote.pricingRevision AS pricingRevision,
                   quote.ruleSetVersionId AS ruleSetVersionId
            FROM BasketQuote quote
            WHERE quote.basket.id = :basketId
              AND quote.pricingRevision = quote.basket.pricingRevision
            """)
    Optional<CurrentQuoteKey> findCurrentKeyByBasketId(@Param("basketId") long basketId);
}
