package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// Turetilmis segmentlerin gece batch materializasyonu. customer_assigned_segment'ten
// ayri tutulur: batch bu tabloyu bastan uretebilir, elle atamalara dokunmaz.
// Uniklik yine DB constraint'inde.
@Entity
@Table(
        name = "customer_segment",
        uniqueConstraints = @UniqueConstraint(columnNames = {"customer_id", "segment"})
)
@Getter
@Setter
public class CustomerSegment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Segment segment;

}
