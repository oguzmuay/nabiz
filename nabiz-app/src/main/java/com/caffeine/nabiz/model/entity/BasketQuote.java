package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.pricing.result.AdjustmentScope;
import jakarta.persistence.Column;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "basket_quote")
@Getter
public class BasketQuote extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "basket_id", nullable = false)
    private Basket basket;

    @Column(name = "pricing_revision", nullable = false)
    private long pricingRevision;

    @Column(name = "rule_set_version_id")
    private Long ruleSetVersionId;

    @Column(name = "initial_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal initialTotal;

    @Column(name = "final_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal finalTotal;

    @OneToMany(mappedBy = "quote", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<BasketQuoteLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "quote", cascade = CascadeType.PERSIST)
    @OrderBy("sortOrder")
    private List<BasketQuoteAdjustment> adjustments = new ArrayList<>();

    protected BasketQuote() {
    }

    public BasketQuote(
            Basket basket,
            long pricingRevision,
            Long ruleSetVersionId,
            BigDecimal initialTotal,
            BigDecimal finalTotal) {
        this.basket = Objects.requireNonNull(basket, "basket");
        if (pricingRevision < 0) {
            throw new IllegalArgumentException("Fiyat revizyonu negatif olamaz");
        }
        this.pricingRevision = pricingRevision;
        this.ruleSetVersionId = ruleSetVersionId;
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

    public void addLine(BasketItem item, BigDecimal initialAmount, BigDecimal finalAmount) {
        lines.add(new BasketQuoteLine(this, item, initialAmount, finalAmount));
    }

    public void addAdjustment(
            int order,
            String ruleName,
            AdjustmentScope scope,
            BasketItem item,
            BigDecimal amount,
            BigDecimal resultingAmount) {
        adjustments.add(new BasketQuoteAdjustment(
                this, order, ruleName, scope, item, amount, resultingAmount));
    }

    public List<BasketQuoteLine> getLines() {
        return Collections.unmodifiableList(lines);
    }

    public List<BasketQuoteAdjustment> getAdjustments() {
        return Collections.unmodifiableList(adjustments);
    }
}
