package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.CampaignType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Getter
@Setter
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    // Her kalem bir kampanya uzerinden satilan bir urune isaret eder (senaryo sarti).
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_id", nullable = false)
    private Campaign campaign;

    @Column(nullable = false)
    private int quantity;

    // Karar 4: satis anindaki efektif birim fiyat (F2 sonrasi) burada dondurulur.
    // Kampanya/urun fiyati sonradan degisse de siparis ne odendiyse onu yansitir.
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    // Urunun satis anindaki referans fiyati (Product.basePrice snapshot'i).
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal basePrice;

    // F2 oncesi cozulmus kampanya fiyati: kullanicinin gordugu indirimli etiket.
    // basePrice + campaignType + discountValue'dan turer; sonradan yuvarlama/kural
    // degisse de dogru sayi kalsin diye ayrica saklanir.
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal campaignPrice;

    // Kullanicinin gordugu kampanya adi (Campaign.name snapshot'i).
    @Column(nullable = false)
    private String campaignName;

    // Kampanya fiyatinin nasil turetildigini acikla/audit icin (snapshot).
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CampaignType campaignType;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal discountValue;

}
