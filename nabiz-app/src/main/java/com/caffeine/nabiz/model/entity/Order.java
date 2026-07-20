package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.OrderStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

// 'order' PostgreSQL'de rezerve kelime; tablo adi tirnaklanir.
// Yalnizca odeme aninda olusur (Karar 14): rezervasyon/sepet Basket'e tasindi,
// bu tablo artik degismez odeme gecmisidir.
@Entity
@Table(name = "\"order\"")
@Getter
@Setter
public class Order extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    // F7 (gunun siparisleri) bu alana dayanir. F6 rezervasyon suresi artik
    // BasketItem'da (Karar 14b); Order odeme aninda dogdugu icin PAID baslar.
    // Siparis + kalemleri tek transaction'da yazilir; PERSIST cascade bunu saglar.
    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    private List<OrderItem> items = new ArrayList<>();

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount;

    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    private List<OrderAdjustment> adjustments = new ArrayList<>();

}
