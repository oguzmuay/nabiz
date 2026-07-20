package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.CampaignType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@Setter
public class Campaign {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Kampanya tek urune baglidir (senaryo: "bir urunun kampanyasi").
    // Cok-urunlu kampanya bilincli olarak elendi (LIMITATIONS §6): tek serilesme
    // noktasi olan kova modelini dagitirdi.
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CampaignType type;

    // Anlami type'a gore degisir (bkz. CampaignType): yuzde, sabit indirim tutari
    // veya sabit fiyat. Efektif kampanya fiyati bundan + basePrice'tan anlik turetilir;
    // ayrica mutlak fiyat saklanmaz (tek dogruluk kaynagi urunun basePrice'i).
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal discountValue;

    // Zaman penceresi UTC (Instant). Aktiflik turetilir: now ∈ [startsAt, endsAt]
    // ve stok > 0. Ayri bir 'active' bayragi tutulmuyor (ikinci dogruluk kaynagi
    // olmasin).
    @Column(nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private Instant endsAt;

}
