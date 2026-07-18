package com.caffeine.nabiz.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// Elle atanan kalici segmentler. Uniklik DB constraint'inde: bir musteri + segment
// bir kez atanabilir.
@Entity
@Table(
        name = "customer_assigned_segment",
        uniqueConstraints = @UniqueConstraint(columnNames = {"customer_id", "segment"})
)
@Getter
@Setter
public class CustomerAssignedSegment {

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
