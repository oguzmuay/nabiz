package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@Setter
public class CustomerMetrics {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 1-1 Customer. Metrikler her sipariste degisir; kimligi tasiyan Customer
    // satirini her sipariste kilitlememek icin ayri tabloda (Stock ile ayni desen).
    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", unique = true, nullable = false)
    private Customer customer;

    // --- Senkron artimli (siparis aninda guncellenir)
    @Column(nullable = false)
    private long totalOrders;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal totalSpent = BigDecimal.ZERO;

    // --- Gece batch: pencere/tercih alanlari (provisional
    @Column(precision = 19, scale = 4)
    private BigDecimal windowSpent;

    private String preferredCategory;

    // Batch'in bu satiri en son ne zaman hesapladigi.
    private Instant lastComputedAt;

}
