package com.caffeine.nabiz.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "basket_quote_line")
@Getter
public class BasketQuoteLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "quote_id", nullable = false)
    private BasketQuote quote;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "basket_item_id", nullable = false)
    private BasketItem basketItem;

    @Column(name = "initial_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal initialTotal;

    @Column(name = "final_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal finalTotal;

    protected BasketQuoteLine() {
    }

    BasketQuoteLine(BasketQuote quote, BasketItem basketItem, BigDecimal initialTotal, BigDecimal finalTotal) {
        this.quote = Objects.requireNonNull(quote, "quote");
        this.basketItem = Objects.requireNonNull(basketItem, "basketItem");
        this.initialTotal = requireNonNegative(initialTotal, "initialTotal");
        this.finalTotal = requireNonNegative(finalTotal, "finalTotal");
    }

    private BigDecimal requireNonNegative(BigDecimal amount, String name) {
        Objects.requireNonNull(amount, name);
        if (amount.signum() < 0) {
            throw new IllegalArgumentException(name + " negatif olamaz");
        }
        return amount;
    }
}
