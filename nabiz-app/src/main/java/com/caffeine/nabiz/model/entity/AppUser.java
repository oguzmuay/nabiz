package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.Role;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// Kimlik dogrulama bilgileri ile kullaniciya ait domain verisinin tek sahibi.
// Sepet, siparis, metrik ve segment kayitlari dogrudan bu entity'ye baglanir.
@Entity
@Getter
@Setter
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    // Bcrypt hash; ham parola hicbir yerde saklanmaz.
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(nullable = false)
    private boolean enabled;

}
