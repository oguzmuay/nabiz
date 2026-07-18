package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

// 'order' PostgreSQL'de rezerve kelime; tablo adi tirnaklanir.
//TODO: Burasi musterinin basket'i gibide davraniyor o yuzden degisebilir.
@Entity
@Table(name = "\"order\"")
@Getter
@Setter
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    // F6 (10 dk rezervasyon suresi) ve F7 (gunun siparisleri) bu alana dayanir.
    @Column(nullable = false)
    private Instant createdAt;

    // Siparis + kalemleri tek transaction'da yazilir; PERSIST cascade bunu saglar.
    // Toplam tutar saklanmaz, kalemlerin snapshot'larindan turetilir.
    @OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)
    private List<OrderItem> items = new ArrayList<>();

}
