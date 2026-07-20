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
@Table(name = "order_adjustment")
@Getter
public class OrderAdjustment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "rule_name", nullable = false)
    private String ruleName;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "resulting_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal resultingAmount;

    protected OrderAdjustment() {
    }

    public OrderAdjustment(
            Order order,
            int sortOrder,
            String ruleName,
            BigDecimal amount,
            BigDecimal resultingAmount) {
        this.order = Objects.requireNonNull(order, "order");
        if (sortOrder < 0 || ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("Order adjustment sırası ve adı geçerli olmalıdır");
        }
        this.sortOrder = sortOrder;
        this.ruleName = ruleName;
        this.amount = Objects.requireNonNull(amount, "amount");
        this.resultingAmount = Objects.requireNonNull(resultingAmount, "resultingAmount");
        if (amount.signum() > 0 || resultingAmount.signum() < 0) {
            throw new IllegalArgumentException("Order adjustment tutarları geçersiz");
        }
    }
}
