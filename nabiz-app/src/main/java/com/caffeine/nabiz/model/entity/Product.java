package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.ProductCategory;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Getter
@Setter
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    private String description;

    // Asagidaki uc alan F2 fiyat kurallarinin okudugu niteliklerdir; kurallar
    // entity gormez, PricingContext record'una tasinir (Karar 5a).
    @Enumerated(EnumType.STRING)
    private ProductCategory category;
    private String originCountry;
    private String sellerId;

    // Vitrin/satis fiyati referansi. Kampanya kendi ozel fiyatini tasir; bu alan
    // urunun kampanya disi referans fiyatidir.
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal basePrice;

    // F7 gun sonu raporunda urun bazinda marj (satis - maliyet) icin gerekli.
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal cost;

    private boolean active;

}
