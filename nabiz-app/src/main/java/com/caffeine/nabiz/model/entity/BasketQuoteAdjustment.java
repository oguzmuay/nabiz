package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.pricing.result.AdjustmentScope;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.Objects;

@Entity
@Table(name = "basket_quote_adjustment")
@Getter
public class BasketQuoteAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "quote_id", nullable = false)
    private BasketQuote quote;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "rule_name", nullable = false)
    private String ruleName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AdjustmentScope scope;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "basket_item_id")
    private BasketItem basketItem;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "resulting_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal resultingAmount;

    protected BasketQuoteAdjustment() {
    }

    BasketQuoteAdjustment(
            BasketQuote quote,
            int sortOrder,
            String ruleName,
            AdjustmentScope scope,
            BasketItem basketItem,
            BigDecimal amount,
            BigDecimal resultingAmount) {
        this.quote = Objects.requireNonNull(quote, "quote");
        if (sortOrder < 0 || ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("Adjustment sırası ve kural adı geçerli olmalıdır");
        }
        this.sortOrder = sortOrder;
        this.ruleName = ruleName;
        this.scope = Objects.requireNonNull(scope, "scope");
        if ((scope == AdjustmentScope.LINE) != (basketItem != null)) {
            throw new IllegalArgumentException("Adjustment hedefi scope ile uyuşmuyor");
        }
        this.basketItem = basketItem;
        this.amount = Objects.requireNonNull(amount, "amount");
        this.resultingAmount = Objects.requireNonNull(resultingAmount, "resultingAmount");
        if (amount.signum() > 0 || resultingAmount.signum() < 0) {
            throw new IllegalArgumentException("Adjustment tutarları geçersiz");
        }
    }
}
