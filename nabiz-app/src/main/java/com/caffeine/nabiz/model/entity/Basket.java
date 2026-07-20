package com.caffeine.nabiz.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.AccessLevel;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

// Odenmemis rezervasyon konteyneri (Karar 14). Order/OrderItem yalnizca odeme
// aninda olusur; sepet ise stok rezerve edilmis ama henuz odenmemis kalemleri
// tutar. Kullanici basina tek Basket (user_id unique, Karar 14c): reserve bu
// satiri bulur ya da olusturur ve yeniden kullanir.
@Entity
@Getter
@Setter
public class Basket extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private AppUser user;

    @Setter(AccessLevel.NONE)
    @Column(name = "pricing_revision", nullable = false)
    private long pricingRevision;

    // Kalemler sepetle ayni transaction'da yazilir; PERSIST cascade bunu saglar
    // (Order.items ile ayni desen). Sepetin durumu yok; yasam dongusu kalemde.
    @OneToMany(mappedBy = "basket", cascade = CascadeType.PERSIST)
    private List<BasketItem> items = new ArrayList<>();

    public long advancePricingRevision() {
        return ++pricingRevision;
    }

}
