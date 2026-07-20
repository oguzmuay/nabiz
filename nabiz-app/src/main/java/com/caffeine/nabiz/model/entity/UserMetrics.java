package com.caffeine.nabiz.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@Setter
public class UserMetrics {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Sik guncellenen metrikleri kullanici kimlik satirindan ayri tutar.
    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", unique = true, nullable = false)
    private AppUser user;

    @Column(nullable = false)
    private long totalOrders;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal totalSpent = BigDecimal.ZERO;

    @Column(precision = 19, scale = 4)
    private BigDecimal windowSpent;

    private String preferredCategory;

    private Instant lastComputedAt;
}
