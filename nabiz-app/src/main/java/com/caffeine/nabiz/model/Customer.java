package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    // Musteri kimligi; ayni email iki musteriye baglanamaz.
    @Column(nullable = false, unique = true)
    private String email;

}
