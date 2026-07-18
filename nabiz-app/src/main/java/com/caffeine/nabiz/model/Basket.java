package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

// Odenmemis rezervasyon konteyneri (Karar 14). Order/OrderItem yalnizca odeme
// aninda olusur; sepet ise stok rezerve edilmis ama henuz odenmemis kalemleri
// tutar. Musteri basina tek Basket (customer_id unique, Karar 14c): reserve bu
// satiri bulur ya da olusturur ve yeniden kullanir.
@Entity
@Getter
@Setter
public class Basket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false, unique = true)
    private Customer customer;

    @Column(nullable = false)
    private Instant createdAt;

    // Kalemler sepetle ayni transaction'da yazilir; PERSIST cascade bunu saglar
    // (Order.items ile ayni desen). Sepetin durumu yok; yasam dongusu kalemde.
    @OneToMany(mappedBy = "basket", cascade = CascadeType.PERSIST)
    private List<BasketItem> items = new ArrayList<>();

}
