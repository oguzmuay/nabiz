package com.caffeine.nabiz.model.entity;

import com.caffeine.nabiz.model.Segment;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// Turetilmis segmentlerin gece batch materializasyonu. user_assigned_segment'ten
// ayri tutulur: batch bu tabloyu bastan uretebilir, elle atamalara dokunmaz.
@Entity
@Table(
        name = "user_segment",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "segment"})
)
@Getter
@Setter
public class UserSegment {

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
