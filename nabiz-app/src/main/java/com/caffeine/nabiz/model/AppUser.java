package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// Uygulama kullanicisi (demo arayuzu - Karar 15). Domain'in Customer'indan ayri
// tutulur: kimlik dogrulama (login) ile is verisi (musteri) farkli sorumluluklar.
// Customer'a opsiyonel baglanti, giris yapan kullaniciyi sepeti/siparisleriyle
// eslestirir; admin bir musteri olmadigi icin bu alan null olabilir.
@Entity
@Getter
@Setter
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    // Bcrypt hash; ham parola hicbir yerde saklanmaz.
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private boolean enabled;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

}
