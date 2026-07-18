package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

// Sepetteki tek rezervasyon kalemi (Karar 14). OrderItem'a benzer, iki farkla:
//  1) fiyat snapshot'i TASIMAZ - sepette dururken fiyat canli okunur; snapshot
//     yalnizca odeme aninda OrderItem'a alinir (Karar 4/14).
//  2) rezervasyon yasam dongusunu tasir - status + createdAt (F6, Karar 14b).
// reserve bu kalemi olustururken kampanya kovasindan atomik stok duser (F1/Karar 6).
@Entity
@Getter
@Setter
public class BasketItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "basket_id", nullable = false)
    private Basket basket;

    // Kalem, bir kampanya uzerinden satilan bir urune isaret eder (OrderItem ile ayni).
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "campaign_id", nullable = false)
    private Campaign campaign;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BasketItemStatus status;

    // F6: kalem bazli 10 dk penceresi. Bu sure icinde odenmeyen ACTIVE kalem
    // EXPIRED'a cekilir ve adedi kampanya kovasina iade edilir (Karar 9, 14b).
    @Column(nullable = false)
    private Instant createdAt;

}
