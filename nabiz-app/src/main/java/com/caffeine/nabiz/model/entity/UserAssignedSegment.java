package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.Segment;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// Elle atanan kalici segmentler. Bir kullaniciya ayni segment yalnizca bir kez atanir.
@Entity
@Table(
        name = "user_assigned_segment",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "segment"})
)
@Getter
@Setter
public class UserAssignedSegment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Segment segment;
}
